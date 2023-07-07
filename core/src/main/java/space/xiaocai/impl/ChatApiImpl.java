package space.xiaocai.impl;

import com.google.gson.Gson;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import space.xiaocai.api.ChatApi;
import space.xiaocai.api.Enums;
import space.xiaocai.api.RequestBody;
import space.xiaocai.api.RequestMapper;
import space.xiaocai.data.ChatRealResponse;
import space.xiaocai.data.ChatRequest;
import space.xiaocai.data.ChatResponse;
import space.xiaocai.util.LogUtil;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

public class ChatApiImpl implements ChatApi {

    private final OkHttpClient client;
    private final Gson gson;

    public ChatApiImpl(Gson gson) {
        this.gson = gson;
        client = new OkHttpClient.Builder()
                .connectTimeout(100, TimeUnit.SECONDS)
                .readTimeout(100, TimeUnit.SECONDS)
                .writeTimeout(100, TimeUnit.SECONDS)
                .build();
    }

    @RequestMapper(value = "/rest/api/v1/chat/completions", method = Enums.RequestMethod.POST)
    @Override
    public ChatResponse chat(@RequestBody ChatRequest chatRequest) {
        String url = "http://127.0.0.1:8070/v1/chat/completions";
        String message = chatRequest.content();
        String jsonBody = "{\n" +
                "  \"model\":\"gpt-3.5-turbo\",\n" +
                "  \"messages\":[{\n" +
                "    \"role\":\"user\",\n" +
                "    \"content\":\"" + message + "\"\n}]\n" +
                "}";
        LogUtil.logInfo("jsonBody:%s", jsonBody);
        Request request = new Request.Builder()
                .url(url)
                .post(okhttp3.RequestBody.create(jsonBody, MediaType.parse("application/json")))
                .build();
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                throw new IOException("Unexpected code " + response);
            }
            String json = response.body().string();
            ChatRealResponse chatRealResponse = gson.fromJson(json, ChatRealResponse.class);
            LogUtil.logInfo("chatRealResponse:%s", chatRealResponse);
            return ChatResponse.create(chatRealResponse.choices().get(0).message().content(), chatRequest.content(), System.currentTimeMillis());
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
}
