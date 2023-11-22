package space.xiaocai.interceptor

import okhttp3.logging.HttpLoggingInterceptor
import space.xiaocai.util.LogUtil

class CustomLogger : HttpLoggingInterceptor.Logger {
    override fun log(message: String) {
        // 在这里使用你自己的日志输出方式，比如 LogUtil.logInfo
        LogUtil.logInfo("okhttp $message")
    }
}