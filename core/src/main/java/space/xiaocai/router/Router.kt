package space.xiaocai.router

import com.google.gson.Gson
import space.xiaocai.api.Enums
import space.xiaocai.api.RequestParamParser
import space.xiaocai.annotations.*
import space.xiaocai.impl.AsyncRequestParser
import space.xiaocai.impl.RequestWithIpParser
import space.xiaocai.impl.SimpleRequestParser
import space.xiaocai.util.Const
import space.xiaocai.util.HttpResUtil
import space.xiaocai.util.LogUtil
import io.netty.channel.ChannelHandlerContext
import io.netty.handler.codec.http.FullHttpRequest
import io.netty.handler.codec.http.HttpMethod
import io.netty.util.CharsetUtil
import org.apache.commons.math3.util.Pair
import java.lang.reflect.InvocationTargetException

class Router(private val gson: Gson) {

    private val methodMap = HashMap<String, Map<Enums.RequestMethod, MethodValue>>()

    fun register(api: Any) {
        val genericInterfaces = api.javaClass.genericInterfaces
        if (genericInterfaces.isEmpty()) {
            LogUtil.logError("api:${api} not implements interface")
            return
        }

        val genericInterface = genericInterfaces[0]
        val methods = (genericInterface as Class<*>).declaredMethods
        LogUtil.logInfo("methods size:${methods.size}")

        methods.forEach { method ->
            if (method.isAnnotationPresent(RequestMapper::class.java)) {
                val annotation = method.getAnnotation(RequestMapper::class.java)
                val parameters = method.parameters
                LogUtil.logInfo("parameters length:${parameters.size}")

                val paramTypes = ArrayList<Pair<Enums.RequestParams, Class<*>>>()
                val methodValueMap = HashMap<Enums.RequestMethod, MethodValue>()

                parameters.forEach { parameter ->
                    if (parameter.isAnnotationPresent(RequestBody::class.java)) {
                        paramTypes.add(Pair.create(Enums.RequestParams.REQUEST_BODY, parameter.type))
                    } else if (parameter.isAnnotationPresent(RequestPath::class.java)) {
                        paramTypes.add(Pair.create(Enums.RequestParams.REQUEST_PATH, parameter.type))
                    } else if (parameter.isAnnotationPresent(RequestQuery::class.java)) {
                        paramTypes.add(Pair.create(Enums.RequestParams.REQUEST_QUERY, parameter.type))
                    }
                    LogUtil.logInfo("annotation method:${annotation.method}")
                }

                methodValueMap[annotation.method] = MethodValue.create(method, api, paramTypes)
                val requestMethod = annotation.method.toString()
                LogUtil.logInfo("requestMethod:$requestMethod")

                methodMap[getKey(requestMethod, annotation.value)] = methodValueMap
            }
        }

        LogUtil.logInfo("methodMap:$methodMap")
    }

    fun filter(request: FullHttpRequest): Boolean {
        val uri = request.uri()
        val methodValueMap = methodMap[getKey(request.method().name(), uri)]
        LogUtil.logInfo("methodMap:$methodMap")
        return methodValueMap == null || !methodValueMap.containsKey(parseHttpMethod(request.method()))
    }

    private fun getKey(requestMethod: String, uri: String): String {
        return requestMethod + "_" + uri
    }

    fun dispatch(request: FullHttpRequest, ctx: ChannelHandlerContext): Any? {
        val uri = request.uri()
        val methodValueMap = methodMap[getKey(request.method().name(), uri)]
        val methodValue = methodValueMap?.get(parseHttpMethod(request.method())) ?: return null

        return try {
            val params = parseParams(methodValue, request, ctx)
            // * 表示展开数组操作符,*params.toTypedArray() 将 params 中的元素一个个传递给 invoke 方法，
            // 使得这些元素成为可变参数
            methodValue.method().invoke(methodValue.instance(), *params.toTypedArray())
        } catch (e: IllegalAccessException) {
            LogUtil.logError("router dispatch error:$e")
            HttpResUtil.serverError(ctx)
            null
        } catch (e: InvocationTargetException) {
            LogUtil.logError("router dispatch error:$e")
            HttpResUtil.serverError(ctx)
            null
        }
    }

    private fun parseParams(methodValue: MethodValue, request: FullHttpRequest, ctx: ChannelHandlerContext): List<Any?> {
        val params = ArrayList<Any?>()

        val paramTypes = methodValue.parmaTypes()
        paramTypes.forEach { paramType ->
            val param = paramType.key
            val typeValue = paramType.value

            when (param) {
                Enums.RequestParams.REQUEST_BODY -> {
                    try {
                        val jsonString = request.content().toString(CharsetUtil.UTF_8)
                        LogUtil.logInfo("jsonString:$jsonString")

                        val paramParser: RequestParamParser<Any> =
                            if (typeValue.isAnnotationPresent(IPAddress::class.java)) {
                                if (methodValue.method().isAnnotationPresent(Async::class.java)) {
                                    AsyncRequestParser(gson, typeValue, getRequestIp(request), ctx)
                                } else {
                                    RequestWithIpParser(gson, typeValue, getRequestIp(request))
                                }
                            } else {
                                SimpleRequestParser<Any>(gson, typeValue)
                            }

                        params.add(paramParser.parse(jsonString))
                    } catch (e: Exception) {
                        LogUtil.logError("gson request body error:$e")
                    }
                }

                Enums.RequestParams.REQUEST_PATH -> {
                    // 解析 path 参数
                }

                Enums.RequestParams.REQUEST_QUERY -> {

                }
            }
        }

        return params
    }

    private fun getRequestIp(request: FullHttpRequest): String {
        if (request.headers().contains("X-Real-IP") || request.headers().contains("User-Agent")) {
            return "${request.headers().get("X-Real-IP")}_${request.headers().get("User-Agent")}"
        }
        return Const.EMPTY
    }

    private fun parseHttpMethod(httpMethod: HttpMethod): Enums.RequestMethod {
        return when (httpMethod) {
            HttpMethod.GET -> Enums.RequestMethod.GET
            HttpMethod.POST -> Enums.RequestMethod.POST
            HttpMethod.PATCH -> Enums.RequestMethod.PATCH
            else -> Enums.RequestMethod.GET
        }
    }

}