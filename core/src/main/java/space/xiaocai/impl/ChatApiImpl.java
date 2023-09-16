package space.xiaocai.impl;

import com.google.gson.Gson;
import okhttp3.*;
import space.xiaocai.api.ChatApi;
import space.xiaocai.data.*;
import space.xiaocai.db.DataManager;
import space.xiaocai.util.LogUtil;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

public class ChatApiImpl implements ChatApi {
    private static final String AUTHORIZATION_HEADER = "Authorization";
    private static String KEY = "eyJhbGciOiJSUzI1NiIsInR5cCI6IkpXVCIsImtpZCI6Ik1UaEVOVUpHTkVNMVFURTRNMEZCTWpkQ05UZzVNRFUxUlRVd1FVSkRNRU13UmtGRVFrRXpSZyJ9.eyJodHRwczovL2FwaS5vcGVuYWkuY29tL3Byb2ZpbGUiOnsiZW1haWwiOiJ4aWFvY2FpOTUyN0BvdXRsb29rLmNvbSIsImVtYWlsX3ZlcmlmaWVkIjp0cnVlfSwiaHR0cHM6Ly9hcGkub3BlbmFpLmNvbS9hdXRoIjp7InVzZXJfaWQiOiJ1c2VyLTNRYzN6VnJLTjNOY3pRWUxaTWduSElveCJ9LCJpc3MiOiJodHRwczovL2F1dGgwLm9wZW5haS5jb20vIiwic3ViIjoid2luZG93c2xpdmV8ODBhY2ExMjEyOTFhZTdkMyIsImF1ZCI6WyJodHRwczovL2FwaS5vcGVuYWkuY29tL3YxIiwiaHR0cHM6Ly9vcGVuYWkub3BlbmFpLmF1dGgwYXBwLmNvbS91c2VyaW5mbyJdLCJpYXQiOjE2OTQ2NjAwNjIsImV4cCI6MTY5NTg2OTY2MiwiYXpwIjoiVGRKSWNiZTE2V29USHROOTVueXl3aDVFNHlPbzZJdEciLCJzY29wZSI6Im9wZW5pZCBlbWFpbCBwcm9maWxlIG1vZGVsLnJlYWQgbW9kZWwucmVxdWVzdCBvcmdhbml6YXRpb24ucmVhZCBvcmdhbml6YXRpb24ud3JpdGUgb2ZmbGluZV9hY2Nlc3MifQ.0FSmEuVjSFSpygOz4D3QLpLFpWqpZZIgqff_tdl1Pi6Tk4sL1o6JhLqsx5TfGidzfUNyKPSxepaYNKzYYZmVKBWIg-iILMkVlHdrYyYAr4VGIkHqZOUUoPOYonX_4hIHkbzhesvGANIANjdRkQZNnsvlUmoQbdUaYvFG4YBVdZxiLxEIBuWiKT-QoLu2EIsx__z0XcAL1R-j2jmR9PrxQM8RWvrY7z-c7kBpCjUi9IENsf5LJSfsc0VfQt491IfTarzG9575wGElAYtH9MeLNLRT32kyCHVs_Iv9PN6n_RSlRLp4mSwccHH74_qRtTD3wArNil471Q9Joyjr05Uq4w";
    private final OkHttpClient client;
    private final Gson gson;
    private final DataManager dataManager;
    private final Map<String, List<ChatRequestMessage>> ipChatMsgRecords;

    public ChatApiImpl(Gson gson, DataManager dataManager) {
        this.gson = gson;
        this.dataManager = dataManager;
        client = new OkHttpClient.Builder()
                .connectTimeout(100, TimeUnit.SECONDS)
                .readTimeout(100, TimeUnit.SECONDS)
                .writeTimeout(100, TimeUnit.SECONDS)
                .build();
        ipChatMsgRecords = new HashMap<>();
    }

    @Override
    public ChatResponse chat(ChatRequest chatRequest) {
        long startTime = System.currentTimeMillis();
        String url = "http://127.0.0.1:8070/v1/chat/completions";
        url = "http://170.178.212.80:8080/imitate/v1/chat/completions";
        String message = chatRequest.content();
        ChatRequestMessage requestMessage = ChatRequestMessage.create("user", message);
        List<ChatRequestMessage> messageList;
        if (ipChatMsgRecords.containsKey(chatRequest.ip())) {
            messageList = ipChatMsgRecords.get(chatRequest.ip());
            if (messageList.size() >= 10) {
                messageList.remove(0);
                messageList.remove(0);
            }
        } else {
            messageList = new ArrayList<>();
            ipChatMsgRecords.put(chatRequest.ip(), messageList);
        }
        LogUtil.logInfo("chat url:%s,chat messages size:%s", chatRequest.ip(), messageList.size());

        messageList.add(requestMessage);

        //List<ChatRequestMessage> chatRequestMessages = Collections.singletonList(requestMessage);
        ChatRealRequest chatRealRequest = ChatRealRequest.create("gpt-3.5-turbo", messageList);

        String jsonBody = gson.toJson(chatRealRequest);
        LogUtil.logInfo("jsonBody:%s", jsonBody);
        Request request = new Request.Builder()
                .header(AUTHORIZATION_HEADER, "Bearer " + KEY)
                .url(url)
                .post(okhttp3.RequestBody.create(jsonBody, MediaType.parse("application/json")))
                .build();
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                LogUtil.logError("chat request error, response code:%d, message:%s", response.code(), response.message());
                throw new IOException("Unexpected code " + response);
            }
            String json = response.body().string();
            ChatRealResponse chatRealResponse = gson.fromJson(json, ChatRealResponse.class);
            LogUtil.logInfo("chatRealResponse:%s", chatRealResponse);

            long endTime = System.currentTimeMillis(); // 记录结束时间（毫秒）

            // 计算执行时间并转换为秒
            double elapsedTimeInSeconds = (endTime - startTime) / 1000.0; // 将毫秒转换为秒
            ChatResponse chatResponse = ChatResponse.create(chatRealResponse.choices().get(0).message().content(),
                    chatRequest.content(), System.currentTimeMillis(), elapsedTimeInSeconds);
            long saveId = dataManager.saveChat(chatResponse);
            LogUtil.logInfo("insert id:%s", saveId);

            messageList.add(ChatRequestMessage.create("assistant", chatResponse.content()));

            return chatResponse;
        } catch (IOException e) {
            LogUtil.logError("chat request IOException e:%s", e);
            throw new RuntimeException(e);
        }
    }

    @Override
    public void updateToken(ChatToken tokens) {
        String url = "http://127.0.0.1:8070/admin/tokens";
        KEY = tokens.tokens().get(0);
        String requestBody = gson.toJson(tokens.tokens());
        RequestBody body = RequestBody.create(requestBody, MediaType.parse("application/json"));
        Request request = new Request.Builder()
                .url(url)
                .header("Content-Type", "application/json")
                .header("Authorization", "xiaocaibaozi")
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
}
