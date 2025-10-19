package space.xiaocai.data

data class GeminiChatRequest(
    val messages: List<GeminiMessage>
)

data class GeminiMessage(
    val role: String,
    val content: String
)
