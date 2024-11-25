package space.xiaocai.data

import com.google.gson.annotations.SerializedName

data class Message(
    val role: String,
    val content: String,
    @SerializedName("content_type") val contentType: String
)

data class RequestData(
    @SerializedName("bot_id") val botId: String,
    @SerializedName("user_id") val userId: String,
    val stream: Boolean,
    @SerializedName("auto_save_history") val autoSaveHistory: Boolean,
    @SerializedName("additional_messages") val additionalMessages: List<Message>
)

