# 10 — Service: AI (OpenAI / Gemini suggestions & translation)

Module: `:aiService` → `core/service/aiService`
Package: `org.simpmusic.aiservice`
Layer: a **service** module. Depends only on `:domain` (for `Lyrics`/`Line` models) + Ktor + the `gemini-kotlin` OpenAI-compatible client. It is consumed by `:data` (`LyricsCanvasRepositoryImpl`, `CommonRepositoryImpl`).

---

## 1. Purpose & responsibility

The AI service is a thin, provider-agnostic wrapper around an **OpenAI-compatible chat-completions API**. It powers two user features:

1. **AI lyric translation (BETA)** — translate synced/plain lyrics into a target language while preserving timestamps. (The only fully-wired use today.)
2. **AI song suggestions** — surfaced in the UI/README as "AI song suggestions". The same client/key plumbing is reused; suggestion prompts run through the same `OpenAI` client.

The user brings **their own API key**. Nothing is sent to any SimpMusic server — requests go straight to Google (Gemini) or OpenAI (or a custom OpenAI-compatible endpoint).

Key design point: there is **one library** — `com.aallam.openai` (vendored/republished as `org.simpmusic.gemini-kotlin:openai-client`, catalog alias `libs.gemini.kotlin`). Gemini is reached through its **OpenAI-compatibility host** (`OpenAIHost.Companion.Gemini`), so a single code path serves all three providers.

```
build.gradle.kts deps:
  implementation(projects.domain)          // Lyrics / Line models
  implementation(libs.ktor.client.core)
  implementation(libs.ktor.client.okhttp)  // engine
  implementation(libs.gemini.kotlin)       // OpenAI-compatible client (aallam openai-kotlin fork)
```

---

## 2. Public API surface (2 classes + 1 enum)

### 2.1 `AIHost` (enum) — provider selector
```kotlin
enum class AIHost { GEMINI, OPENAI, CUSTOM_OPENAI }
```

### 2.2 `AiClient` — the stateful facade injected everywhere
A long-lived singleton (created once in `DatabaseModule` Koin) whose mutable config properties **rebuild** the underlying `AiService` on every change. This lets `CommonRepositoryImpl` push live DataStore values into it.

```kotlin
class AiClient {
    var host: AIHost            = AIHost.GEMINI   // setter → rebuildAiService()
    var apiKey: String?         = null            // setter → rebuildAiService()
    var customModelId: String?  = null            // setter → rebuildAiService()
    var customBaseUrl: String?  = null            // setter → rebuildAiService()
    var customHeaders: Map<String,String>? = null // setter → rebuildAiService()

    suspend fun translateLyrics(inputLyrics: Lyrics, targetLanguage: String): Result<Lyrics>
}
```

- `rebuildAiService()` constructs a fresh `AiService` **only when `apiKey != null`**; otherwise the internal service is `null` and calls fail with `IllegalStateException("AI service is not initialized…")`.
- `translateLyrics` wraps the inner call in `runCatching` and adds a **sanity gate**: it rejects results where **>80 % of translatable lines are unchanged** (treated as "same language or translation failed"). "Translatable" = non-empty, non-`♫` line.

### 2.3 `AiService` — the actual request builder
```kotlin
class AiService(
    aiHost: AIHost = AIHost.GEMINI,
    apiKey: String,
    customModelId: String? = null,
    customBaseUrl: String? = null,
    customHeaders: Map<String,String>? = null,
) {
    suspend fun translateLyrics(inputLyrics: Lyrics, targetLanguage: String): Lyrics
}
```

Lazily builds the `OpenAI` client by host:
| host | client | default model |
|------|--------|---------------|
| `GEMINI` | `OpenAI(host = Gemini, token = apiKey)` | `gemini-2.0-flash` |
| `OPENAI` | `OpenAI(token = apiKey)` | `gpt-4o` |
| `CUSTOM_OPENAI` | `OpenAI(OpenAIConfig(token, host = OpenAIHost(customBaseUrl ?: "https://api.openai.com/v1/"), headers = customHeaders ?: {}))` | `gpt-4o` |

`customModelId` (when non-empty) overrides the default for any host.

---

## 3. The translation algorithm (step by step)

This is the core flow. Reproduce it exactly — it is engineered to keep AI output aligned to timestamps.

1. **Pre-flight**: require `inputLyrics.lines`; else throw.
2. **Build an index→text map** of only translatable lines: skip empty and `"♫"` lines. Key = the line's original index as a `String`. (Empty map → throw "No translatable lyrics lines found".)
3. **Serialize** the map to JSON via `MapSerializer(String, String)`.
4. **Chat request** (`chatCompletionRequest`):
   - `model` = resolved model id.
   - `responseFormat = ChatResponseFormat.jsonSchema(aiResponseJsonSchema)` — a JSON-schema-constrained response named `ai_translation_schema`, `strict = false`, shape: `{ "translations": { "<index>": "<string>", … } }` with `translations` required and `additionalProperties: string`.
   - **System prompt** (verbatim intent): "You are a song lyrics translation assistant." Detect the dominant language; **if it equals the target → return an EMPTY `translations` object** (don't translate/paraphrase); otherwise translate **values only**, keep **all keys**, keep the **exact same number of entries**, never merge/split/add/remove, preserve meaning/tone/emotion.
   - **User messages**: two content blocks — `"Target language: $targetLanguage"` and `"Input lyrics: $inputJson"`.
5. **Parse response**: take `choices.first().message.content`. Strip a possible ```json … ``` fence (regex ``` ```json\s*([\s\S]*?)``` ```, then `.replace("```json","").replace("```","")`). `decodeFromString<TranslationResponse>`.
6. **Empty translations** → throw "Input lyrics are already in the target language (…). Translation aborted." (this is the "same language" signal bubbling up).
7. **Re-stitch**: `lines.mapIndexed` — for each original line, if the translated map has its index, emit a new `Line(startTimeMs, endTimeMs, words = translated, syllables = null)`; otherwise keep the original line untouched (preserves `♫`/empty + syllables). **Timestamps always preserved.**
8. Return `Lyrics(error = false, lines = translatedLines, syncType = inputLyrics.syncType)`.

JSON parser config: `Json { ignoreUnknownKeys = true; isLenient = true; explicitNulls = false }`.

```kotlin
@Serializable
data class TranslationResponse(val translations: Map<String, String> = emptyMap())
```

---

## 4. Configuration & wiring (how the key reaches the client)

The `AiClient` is a Koin `single` created in `:data`’s `DatabaseModule`:
```kotlin
// core/data/.../di/DatabaseModule.kt
single { AiClient() }
```

`CommonRepositoryImpl` (eagerly started, `createdAtStart = true`) **streams DataStore values into the singleton** via long-lived `collectLatest` jobs, so changing a setting takes effect immediately:
```kotlin
dataStoreManager.aiProvider.collectLatest      { aiClient.host = when(it){ GEMINI->… OPENAI->… CUSTOM_OPENAI->… else->GEMINI } }
dataStoreManager.aiApiKey.collectLatest        { aiClient.apiKey       = it.ifEmpty { null } }
dataStoreManager.customModelId.collectLatest   { aiClient.customModelId = it.ifEmpty { null } }
dataStoreManager.customOpenAIBaseUrl.collectLatest { aiClient.customBaseUrl = it.ifEmpty { null } }
dataStoreManager.customOpenAIHeaders.collectLatest { aiClient.customHeaders = parse(it) }
```

### Relevant DataStore keys (see `02-settings-and-preferences.md` / `05-domain-layer.md`)
| Flow / setter | Meaning |
|---|---|
| `aiProvider` (consts `AI_PROVIDER_GEMINI="gemini"`, `AI_PROVIDER_OPENAI="openai"`, `AI_PROVIDER_CUSTOM_OPENAI="custom_openai"`) | which `AIHost` |
| `setAIApiKey` / `aiApiKey` | the user’s key |
| `customModelId` / `setCustomModelId` | override model id |
| `customOpenAIBaseUrl` / `setCustomOpenAIBaseUrl` | base URL for `CUSTOM_OPENAI` |
| `customOpenAIHeaders` / `setCustomOpenAIHeaders` | extra headers (serialized map) |
| `useAITranslation` / `setUseAITranslation` | master toggle for AI translation |
| `enableTranslateLyric` / `setEnableTranslateLyric` | enable lyric translation at all |
| `translationLanguage` / `setTranslationLanguage` | target language code |

### Consumption
- **`LyricsCanvasRepositoryImpl.translateLyrics(...)`** (`:data`) calls `aiClient.translateLyrics(lyrics, targetLanguage)` when translation is enabled — this is the seam the NowPlaying lyrics UI hits. See `09-service-lyrics.md`.
- Settings UI for provider/key/model/base-url/headers lives in `SettingScreen.kt` + `SettingsViewModel`.

---

## 5. Gotchas & edge cases

- **No key ⇒ no service.** `AiClient` silently keeps `aiService = null` until a key is set; every call throws a clear `IllegalStateException`. UI must surface this.
- **Same-language detection happens twice**: once by the model (returns empty `translations`) and once by `AiClient` (the >80 %-unchanged gate). Keep both — the gate catches models that ignore the instruction.
- **Fence-stripping is mandatory** — Gemini frequently wraps JSON in ```json fences despite `responseFormat`. Don’t remove the regex.
- **`strict = false`** on the JSON schema is intentional; Gemini’s OpenAI-compat layer rejects some strict schemas.
- Timestamps/syllables of skipped lines are preserved verbatim; never re-index lines.
- Gemini default model is `gemini-2.0-flash`; OpenAI default `gpt-4o`. These are sensible but user-overridable.
- The module is `commonMain`-only (no platform actuals) — it works on Android, Desktop, iOS via the OkHttp/Ktor engine.

---

## 6. Reconstruction checklist

1. Create module `:aiService` at `core/service/aiService` with `kotlin-multiplatform` + `kotlin-serialization`, `commonMain` deps: `projects.domain`, `ktor-client-core`, `ktor-client-okhttp`, `gemini-kotlin`.
2. Add `enum AIHost { GEMINI, OPENAI, CUSTOM_OPENAI }`.
3. Implement `AiService(aiHost, apiKey, customModelId?, customBaseUrl?, customHeaders?)` with the lazy `OpenAI` client selector and lazy model selector (table in §2.3) and the lenient `Json` config.
4. Implement `translateLyrics` exactly per §3 (index map → schema-constrained chat request → fence-strip → re-stitch with preserved timestamps). Include the verbatim system prompt and the `ai_translation_schema` JSON schema (`strict = false`).
5. Implement `AiClient` with the five mutable config props that call `rebuildAiService()`, the `apiKey != null` guard, and the >80 %-unchanged rejection gate.
6. Add `single { AiClient() }` to `:data` `DatabaseModule`; in `CommonRepositoryImpl` add the `collectLatest` jobs that push `aiProvider/aiApiKey/customModelId/customOpenAIBaseUrl/customOpenAIHeaders` into the singleton.
7. Add the DataStore keys in §4 to `DataStoreManager` (domain) + its impl (data) and the provider/key/model/base-url/headers controls in `SettingScreen`.
8. Wire `LyricsCanvasRepositoryImpl.translateLyrics` to call `aiClient.translateLyrics` (cross-ref `09-service-lyrics.md`).
9. **Verify** with JetBrains MCP diagnostics (do not build). Manual test: set a Gemini key → translate a known song into another language → confirm timestamps unchanged and same-language input is rejected.

### Cross-references
- `09-service-lyrics.md` — the translation consumer (lyrics pipeline).
- `06-data-layer.md` — `CommonRepositoryImpl` live-config wiring, `LyricsCanvasRepositoryImpl`.
- `02-settings-and-preferences.md` / `05-domain-layer.md` — the AI DataStore keys.
- `18-di-koin.md` — `AiClient` single registration.
