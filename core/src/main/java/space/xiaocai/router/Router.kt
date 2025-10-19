package space.xiaocai.router

import com.google.gson.Gson
import io.netty.channel.ChannelHandlerContext
import io.netty.handler.codec.http.FullHttpRequest
import io.netty.handler.codec.http.HttpMethod
import io.netty.handler.codec.http.multipart.*
import io.netty.util.CharsetUtil
import org.apache.commons.math3.util.Pair
import space.xiaocai.annotations.*
import space.xiaocai.api.ChatApi
import space.xiaocai.api.Enums
import space.xiaocai.api.RequestParamParser
import space.xiaocai.db.DataManager
import space.xiaocai.impl.*
import space.xiaocai.util.Const
import space.xiaocai.util.HttpResUtil
import space.xiaocai.util.LogUtil
import java.lang.reflect.InvocationTargetException
import java.net.URI

class Router(private val gson: Gson, private val dataManager: DataManager) {

    private val methodMap = HashMap<String, Map<Enums.RequestMethod, MethodValue>>()

    fun register(api: Any) {
        val instance = if (api is ChatApi) {
            ChatApiImpl(gson, dataManager)
        } else {
            api
        }

        val genericInterfaces = instance.javaClass.genericInterfaces
        if (genericInterfaces.isEmpty()) {
            LogUtil.logError("api:${instance} not implements interface")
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
                    } else if (parameter.isAnnotationPresent(RequestPart::class.java)) {
                        paramTypes.add(Pair.create(Enums.RequestParams.REQUEST_PART, parameter.type))
                    } else if (parameter.isAnnotationPresent(RequestContext::class.java)) {
                        paramTypes.add(Pair.create(Enums.RequestParams.REQUEST_CONTEXT, parameter.type))
                    } else if (parameter.isAnnotationPresent(RequestSelf::class.java)) {
                        paramTypes.add(Pair.create(Enums.RequestParams.REQUEST_SELF, parameter.type))
                    } else if (parameter.isAnnotationPresent(IPAddress::class.java)) {
                        paramTypes.add(Pair.create(Enums.RequestParams.IP_ADDRESS, parameter.type))
                    }
                    LogUtil.logInfo("annotation method:${annotation.method}")
                }

                methodValueMap[annotation.method] = MethodValue.create(method, instance, paramTypes)
                val requestMethod = annotation.method.toString()
                LogUtil.logInfo("requestMethod:$requestMethod")

                methodMap[getKey(requestMethod, annotation.value)] = methodValueMap
            }
        }

        LogUtil.logInfo("methodMap:$methodMap")
    }

    fun filter(request: FullHttpRequest): Boolean {
        val uri = request.uri()
        val methodValueMap = methodMap[getKey(request.method().name(), URI(uri).path)]
        return methodValueMap == null || !methodValueMap.containsKey(parseHttpMethod(request.method()))
    }

    private fun getKey(requestMethod: String, uri: String): String {
        return requestMethod + "_" + uri
    }

    fun dispatch(request: FullHttpRequest, ctx: ChannelHandlerContext): Any? {
        val uri = request.uri()
        val methodValueMap = methodMap[getKey(request.method().name(), URI(uri).path)]
        val methodValue = methodValueMap?.get(parseHttpMethod(request.method())) ?: return null

        return try {
            val params = parseParams(methodValue, request, ctx)
            LogUtil.logInfo("params:%s", params)
            // * 表示展开数组操作符,*params.toTypedArray() 将 params 中的元素一个个传递给 invoke 方法，
            // 使得这些元素成为可变参数
            methodValue.method().invoke(methodValue.instance(), *params.toTypedArray())
        } catch (e: IllegalAccessException) {
            LogUtil.logError("router dispatch error:${e.message}")
            HttpResUtil.serverError(ctx)
            null
        } catch (e: InvocationTargetException) {
            LogUtil.logError("router dispatch error:${e.message}")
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

            when (param!!) {
                Enums.RequestParams.REQUEST_BODY -> {
                    try {
                        val content = request.content()
                        val jsonString = content.toString(CharsetUtil.UTF_8)
                        LogUtil.logInfo("jsonString:$jsonString")

                        if (typeValue == String::class.java) {
                            params.add(jsonString)
                        } else {
                            // Directly parse from the content buffer's reader for objects
                            val requestObject = gson.fromJson(jsonString, typeValue)
                            // Handle IPAddress annotation if present
                            if (typeValue.isAnnotationPresent(IPAddress::class.java)) {
                                val ipField = typeValue.getDeclaredField("ipAddress")
                                ipField.isAccessible = true
                                ipField.set(requestObject, getRequestIp(request))
                            }
                             if (typeValue.isAnnotationPresent(RequestContext::class.java)) {
                                val contextField = typeValue.getDeclaredField("context")
                                contextField.isAccessible = true
                                contextField.set(requestObject, ctx)
                            }
                            params.add(requestObject)
                        }
                    } catch (e: Exception) {
                        LogUtil.logError("gson request body error:$e")
                        // Add null to maintain parameter order in case of error
                        params.add(null)
                    }
                }

                Enums.RequestParams.REQUEST_PATH -> {
                    // 解析 path 参数
                    val uri = request.uri()
                    LogUtil.logInfo("request path uri:%s", uri)
                }

                Enums.RequestParams.REQUEST_QUERY -> {
                    val uri = URI(request.uri())
                    LogUtil.logInfo("request query uri:%s", uri)
                    val queryParams = uri.query // "prompt=%E5%A5%BD%E7%9A%84%E6%88%91%E7%9F%A5%E9%81%93%E4%BA%86"
                    LogUtil.logInfo("queryParams:%s", queryParams)

                    val paramsMap = queryParams.split("&").associate {
                        val (key, value) = it.split("=")
                        key to java.net.URLDecoder.decode(value, "UTF-8")
                    }
                    paramsMap.values.forEach { value->
                        params.add(value)
                    }
                }
                Enums.RequestParams.REQUEST_CONTEXT ->{
                    params.add(ctx)
                }

                Enums.RequestParams.REQUEST_SELF -> {
                    params.add(request)
                }

                Enums.RequestParams.REQUEST_PART -> {
                    try {
                        val decoder = HttpPostRequestDecoder(DefaultHttpDataFactory(), request)
                        val multipartData = HashMap<String, Any>().apply { put("decoder", decoder) }

                        for (data in decoder.bodyHttpDatas) {
                            when (data.httpDataType!!) {
                                InterfaceHttpData.HttpDataType.Attribute -> {
                                    val attribute = data as Attribute
                                    multipartData[attribute.name] = attribute.value
                                }
                                InterfaceHttpData.HttpDataType.FileUpload -> {
                                    val fileUpload = data as FileUpload
                                    if (fileUpload.isCompleted) {
                                        multipartData[fileUpload.name] = fileUpload
                                    }
                                }
                                else -> {}
                            }
                        }
                        params.add(multipartData)
                    } catch (e: Exception) {
                        LogUtil.logError("Error parsing multipart data: ${e.message}")
                        params.add(HashMap<String, Any>())
                    }
                }
                Enums.RequestParams.IP_ADDRESS -> {
                    params.add(getRequestIp(request))
                }
            }
        }

        return params
    }

    private fun getRequestIp(request: FullHttpRequest): String {
        if (request.headers().contains("X-Real-IP") || request.headers().contains("User-Agent")) {
            return "${request.headers().get("X-Real-IP")}_${request.headers().get("User-Agent")}"
        }
        return HttpResUtil.getIpAddressFromChannel(request.headers(), null)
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