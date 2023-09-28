package space.xiaocai.impl;

import com.google.gson.Gson;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.http.*;
import okhttp3.*;
import org.jetbrains.annotations.NotNull;
import space.xiaocai.api.ChatApi;
import space.xiaocai.configs.AppConfig;
import space.xiaocai.data.*;
import space.xiaocai.db.DataManager;
import space.xiaocai.util.HttpResUtil;
import space.xiaocai.util.LogUtil;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static space.xiaocai.util.HttpResUtil.SERVER_NAME;

public class ChatApiImpl implements ChatApi {
    private static final String AUTHORIZATION_HEADER = "Authorization";
    private final OkHttpClient client;
    private final Gson gson;
    private final DataManager dataManager;
    private final Map<String, List<ChatRequestMessage>> ipChatMsgRecords;
    private BlockingQueue<String> chatKeys;

    public ChatApiImpl(Gson gson, DataManager dataManager) {
        this.gson = gson;
        this.dataManager = dataManager;
        client = new OkHttpClient.Builder()
                .connectTimeout(100, TimeUnit.SECONDS)
                .readTimeout(100, TimeUnit.SECONDS)
                .writeTimeout(100, TimeUnit.SECONDS)
                .build();
        ipChatMsgRecords = new HashMap<>();
        chatKeys = getChatKeys();
    }

    private BlockingQueue<String> getChatKeys() {
        return new LinkedBlockingQueue<>(Arrays.asList(AppConfig.getInstance().getChatKey().split(",")));
    }

    @Override
    public ChatResponse chat(ChatRequest chatRequest) {
        String key;
        try {
            LogUtil.logInfo("before take chatKeys size:%s", chatKeys.size());
            key = chatKeys.take();
            LogUtil.logInfo("after take chatKeys size:%s", chatKeys.size());
        } catch (InterruptedException e) {
            LogUtil.logError("chat request IOException e:%s", e);
            if (chatRequest.context() != null) {
                HttpResUtil.serverError(chatRequest.context());
            }
            throw new RuntimeException(e);
        }
        AppConfig appConfig = AppConfig.getInstance();
        String url = appConfig.getChatUrl();
        String message = chatRequest.content();
        ChatRequestMessage requestMessage = ChatRequestMessage.create("user", message);
        List<ChatRequestMessage> messageList;
        if (ipChatMsgRecords.containsKey(chatRequest.ipAddress())) {
            messageList = ipChatMsgRecords.get(chatRequest.ipAddress());
            if (messageList.size() >= 10) {
                messageList.remove(0);
                messageList.remove(0);
            }
        } else {
            messageList = new ArrayList<>();
            ipChatMsgRecords.put(chatRequest.ipAddress(), messageList);
        }
        LogUtil.logInfo("chat server ip nums:%s,chat url:%s,chat messages size:%s", ipChatMsgRecords.size(),
                chatRequest.ipAddress(), messageList.size());
        messageList.add(requestMessage);

        ChatRealRequest chatRealRequest = ChatRealRequest.create("gpt-3.5-turbo", messageList);
        String jsonBody = gson.toJson(chatRealRequest);
        LogUtil.logInfo("jsonBody:%s", jsonBody);
        Request request = new Request.Builder()
                .header(AUTHORIZATION_HEADER, "Bearer " + key)
                .url(url)
                .post(okhttp3.RequestBody.create(jsonBody, MediaType.parse("application/json")))
                .build();
        ChatCallback chatCallback = new ChatCallback(chatRequest, dataManager, messageList, gson,
                ipChatMsgRecords, chatKeys, key);
        client.newCall(request).enqueue(chatCallback);
        return ChatResponse.EMPTY;
    }

    @Override
    public void updateToken(ChatToken tokens) {
        AppConfig appConfig = AppConfig.getInstance();
        String url = appConfig.getUpdateTokenUrl();
        String chatKey = String.join(",", tokens.tokens());
        LogUtil.logInfo("updateToken chatKey:%s", chatKey);
        appConfig.setChatKey(chatKey);
        chatKeys = getChatKeys();
        String requestBody = gson.toJson(tokens.tokens());
        RequestBody body = RequestBody.create(requestBody, MediaType.parse("application/json"));
        Request request = new Request.Builder()
                .url(url)
                .header("Content-Type", "application/json")
                .header("Authorization", appConfig.getAuthorization())
                .patch(body)
                .build();

        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                LogUtil.logError("updateToken request error, response code:%d, message:%s", response.code(), response.message());
                throw new IOException("Unexpected code " + response);
            }
            LogUtil.logInfo("updateToken success ,value:%s ", tokens);
        } catch (IOException e) {
            LogUtil.logError("updateToken request IOException e:%s", e);
            throw new RuntimeException(e);
        }
    }

    @Override
    public List<ChatResponse> getChatListToday() {
        return dataManager.getChatResponseToday();
    }

    @Override
    public ChatCount getChatListSizeToday() {
        return ChatCount.create(getChatListToday().size());
    }

    @Override
    public List<ChatResponse> getChatListHistory() {
        return dataManager.getAllChatResponse();
    }

    private static class ChatCallback implements Callback {

        private final @NotNull ChatRequest chatRequest;
        private final @NotNull DataManager dataManager;
        private final long startTime;
        private final List<ChatRequestMessage> messageList;
        private final @NotNull Gson gson;
        private final @NotNull Map<String, List<ChatRequestMessage>> ipChatMsgRecords;
        private final String key;
        private final BlockingQueue<String> chatKeys;

        public ChatCallback(@NotNull ChatRequest chatRequest, @NotNull DataManager dataManager,
                            @NotNull List<ChatRequestMessage> messageList, @NotNull Gson gson,
                            @NotNull Map<String, List<ChatRequestMessage>> ipChatMsgRecords, BlockingQueue<String> chatKeys, String key) {
            this.chatRequest = chatRequest;
            this.dataManager = dataManager;
            this.messageList = messageList;
            this.gson = gson;
            this.ipChatMsgRecords = ipChatMsgRecords;
            this.chatKeys = chatKeys;
            this.key = key;
            startTime = System.currentTimeMillis();
        }

        @Override
        public void onFailure(@NotNull Call call, @NotNull IOException e) {
            LogUtil.logError("chat request IOException e:%s", e);
            chatKeys.offer(key);
            LogUtil.logInfo("onFailure offer chatKeys size:%s", chatKeys.size());
            ipChatMsgRecords.remove(chatRequest.ipAddress());
            HttpResponse response = new DefaultHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.INTERNAL_SERVER_ERROR);
            response.headers().set(HttpHeaderNames.SERVER, SERVER_NAME);
            chatRequest.context().writeAndFlush(response).addListener(ChannelFutureListener.CLOSE);
        }

        @Override
        public void onResponse(@NotNull Call call, @NotNull Response response) throws IOException {
            chatKeys.offer(key);
            LogUtil.logInfo("onResponse offer chatKeys size:%s", chatKeys.size());
            try {
                String json = response.body().string();
                ChatRealResponse chatRealResponse = gson.fromJson(json, ChatRealResponse.class);
                LogUtil.logInfo("chatRealResponse:%s", chatRealResponse);

                long endTime = System.currentTimeMillis(); // 记录结束时间（毫秒）

                // 计算执行时间并转换为秒
                double elapsedTimeInSeconds = (endTime - startTime) / 1000.0; // 将毫秒转换为秒
                ChatResponse chatResponse = ChatResponse.create(chatRealResponse.choices().get(0).message().content(),
                        chatRequest.content(), System.currentTimeMillis(), elapsedTimeInSeconds, chatRequest.ipAddress());
                long saveId = dataManager.saveChat(chatResponse);
                LogUtil.logInfo("insert id:%s", saveId);

                messageList.add(ChatRequestMessage.create("assistant", chatResponse.content()));

                ByteBuf buf = Unpooled.wrappedBuffer(gson.toJson(chatResponse).getBytes());
                DefaultHttpResponse res = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.OK, buf, true);
                HttpHeaders headers = res.headers();
                headers.add(HttpHeaderNames.CONNECTION, HttpHeaderValues.CLOSE);
                headers.add(HttpHeaderNames.CONTENT_TYPE, HttpHeaderValues.APPLICATION_JSON);
                ChannelHandlerContext context = chatRequest.context();
                if (context != null) {
                    context.writeAndFlush(res).addListener(ChannelFutureListener.CLOSE);
                }
            } catch (Exception e) {
                if (chatRequest.context() != null) {
                    HttpResUtil.serverError(chatRequest.context());
                }
            }
        }
    }

}
