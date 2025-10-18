package space.xiaocai.data

import com.google.gson.annotations.SerializedName

data class GeminiStreamResponse(
    @SerializedName("candidates")
    val candidates: List<Candidate>,
    @SerializedName("usageMetadata")
    val usageMetadata: UsageMetadata? = null
)

data class Candidate(
    @SerializedName("content")
    val content: Content,
    @SerializedName("index")
    val index: Int,
    @SerializedName("groundingMetadata")
    val groundingMetadata: GroundingMetadata? = null
)

data class Content(
    @SerializedName("parts")
    val parts: List<Part>,
    @SerializedName("role")
    val role: String
)

data class Part(
    @SerializedName("text")
    val text: String,
    @SerializedName("thought")
    val thought: Boolean? = null
)

data class GroundingMetadata(
    // Define properties if needed, currently empty in the example
    val empty: String? = null
)

data class UsageMetadata(
    @SerializedName("promptTokenCount")
    val promptTokenCount: Int,
    @SerializedName("candidatesTokenCount")
    val candidatesTokenCount: Int,
    @SerializedName("totalTokenCount")
    val totalTokenCount: Int
)
