package space.xiaocai.interceptor

import okhttp3.Interceptor
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody
import okhttp3.Response
import space.xiaocai.util.LogUtil
import java.io.IOException
import java.nio.Buffer
import java.nio.charset.Charset

class LoggingInterceptor : Interceptor {
    private val UTF8 = Charset.forName("UTF-8")
    private val JSON_MEDIA_TYPE = "application/json; charset=UTF-8".toMediaTypeOrNull()

    @Throws(IOException::class)
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()

        // Log the request details
        LogUtil.logInfo("Request: ${request.method} ${request.url}")
        LogUtil.logInfo("Headers: ${request.headers}")

        // Log the request body if present and Content-Type is JSON
        request.body?.let {
            if (request.headers["Content-Type"]?.startsWith("application/json") == true) {
                LogUtil.logInfo("Request Body: ${it.toString()}")
            }
        }

        // Proceed with the request
        val response = chain.proceed(request)

        // Log the response details
        LogUtil.logInfo("Response: ${response.code} ${response.message}")
        LogUtil.logInfo("Headers: ${response.headers}")

        return response
    }

    private fun bodyToString(requestBody: RequestBody): String {
        return requestBody.toString()
    }
}