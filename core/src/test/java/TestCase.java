import okhttp3.*;
import okhttp3.logging.HttpLoggingInterceptor;
import space.xiaocai.interceptor.CustomLogger;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public class TestCase {


    public static void main(String[] args) throws Exception {
//        // JSON 数据
//        String jsonInputString = "{\n" +
//                "     \"model\": \"gpt-3.5-turbo\",\n" +
//                "     \"messages\": [{\"role\":\"user\",\"content\":\"1111\"}]\n" +
//                "   }";
//
//        // 创建 URL 对象
//        try {
//            URL url = new URL("http://142.171.83.97:7999/v1/chat/completions");
//            HttpURLConnection con = (HttpURLConnection) url.openConnection();
//            con.setRequestMethod("POST");
//
//            // 添加请求头
//            con.setRequestProperty("Content-Type", "application/json;");
//            con.setRequestProperty("Authorization", "Bearer eyJhbGciOiJSUzI1NiIsInR5cCI6IkpXVCIsImtpZCI6Ik1UaEVOVUpHTkVNMVFURTRNMEZCTWpkQ05UZzVNRFUxUlRVd1FVSkRNRU13UmtGRVFrRXpSZyJ9.eyJodHRwczovL2FwaS5vcGVuYWkuY29tL3Byb2ZpbGUiOnsiZW1haWwiOiJ4aWFvY2FpOTUyN0BvdXRsb29rLmNvbSIsImVtYWlsX3ZlcmlmaWVkIjp0cnVlfSwiaHR0cHM6Ly9hcGkub3BlbmFpLmNvbS9hdXRoIjp7InBvaWQiOiJvcmctd1ZkY2xzZTNOOWlJak4xS0N4OVlMeHV4IiwidXNlcl9pZCI6InVzZXItM1FjM3pWcktOM05jelFZTFpNZ25ISW94In0sImlzcyI6Imh0dHBzOi8vYXV0aDAub3BlbmFpLmNvbS8iLCJzdWIiOiJ3aW5kb3dzbGl2ZXw4MGFjYTEyMTI5MWFlN2QzIiwiYXVkIjpbImh0dHBzOi8vYXBpLm9wZW5haS5jb20vdjEiLCJodHRwczovL29wZW5haS5vcGVuYWkuYXV0aDBhcHAuY29tL3VzZXJpbmZvIl0sImlhdCI6MTcwMDYxNjg5OSwiZXhwIjoxNzAxNDgwODk5LCJhenAiOiJUZEpJY2JlMTZXb1RIdE45NW55eXdoNUU0eU9vNkl0RyIsInNjb3BlIjoib3BlbmlkIGVtYWlsIHByb2ZpbGUgbW9kZWwucmVhZCBtb2RlbC5yZXF1ZXN0IG9yZ2FuaXphdGlvbi5yZWFkIG9yZ2FuaXphdGlvbi53cml0ZSBvZmZsaW5lX2FjY2VzcyJ9.Xrz12Ukb8ih5xQQiAOEt3SkAkyd0-zKTOz0XJoA3Novn8pMUsBrOM6dmEjO5er4RteNgxmNjPHzntLpmLQhWGrdeeNQqWGK2leRDvfp_gssk0IdUqClc1w0X4fALGHvDkL9rvimaZ6IHEOJz8G7dlEg0kXcFZBBcfbUvlBUlooh9WnJZgE525u8Q4OuOOeO0Ovx-2NbXbYVgRFvcaTHlV_B-tsHMtLF6wWglhblFonWu5ewpsjTAC4M1bpg-R2cHGPCtknCbNQtTszNmR0ngKZ9r6YYynSaNzrUl13yuBuomSB27BatDte5RQkwSl6QDLQLPD5qm9XHA_4IwYotZYA");
//            con.setDoOutput(true);
//
//            // 发送 JSON 请求数据
//            try (OutputStream os = con.getOutputStream()) {
//                byte[] input = jsonInputString.getBytes(StandardCharsets.UTF_8);
//                os.write(input, 0, input.length);
//            }
//
//            // 从连接获取响应码
//            int responseCode = con.getResponseCode();
//            System.out.println("POST Response Code :: " + responseCode);
//
//            // 处理响应
//            try (BufferedReader br = new BufferedReader(
//                    new InputStreamReader(con.getInputStream(), StandardCharsets.UTF_8))) {
//                StringBuilder response = new StringBuilder();
//                String responseLine = null;
//                while ((responseLine = br.readLine()) != null) {
//                    response.append(responseLine.trim());
//                }
//                System.out.println(response.toString());
//            }
//
//        } catch (Exception e) {
//            e.printStackTrace();
//        }

        // 创建OkHttpClient实例，并添加日志拦截器
        OkHttpClient client = new OkHttpClient.Builder()
                .addInterceptor(new HttpLoggingInterceptor(new CustomLogger()).setLevel(HttpLoggingInterceptor.Level.BODY))
                .build();
        MediaType mediaType = MediaType.parse("application/json");
        RequestBody body = RequestBody.create(mediaType, "{\n" +
                "    \"model\": \"gpt-3.5-turbo\",\n" +
                "    \"messages\": [\n" +
                "        {\n" +
                "            \"role\": \"user\",\n" +
                "            \"content\": \"1111\"\n" +
                "        }\n" +
                "    ]\n" +
                "}");
        // 创建请求
        Request request = new Request.Builder()
                .url("http://142.171.83.97:7999/v1/chat/completions")
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer eyJhbGciOiJSUzI1NiIsInR5cCI6IkpXVCIsImtpZCI6Ik1UaEVOVUpHTkVNMVFURTRNMEZCTWpkQ05UZzVNRFUxUlRVd1FVSkRNRU13UmtGRVFrRXpSZyJ9.eyJodHRwczovL2FwaS5vcGVuYWkuY29tL3Byb2ZpbGUiOnsiZW1haWwiOiJ4aWFvY2FpOTUyN0BvdXRsb29rLmNvbSIsImVtYWlsX3ZlcmlmaWVkIjp0cnVlfSwiaHR0cHM6Ly9hcGkub3BlbmFpLmNvbS9hdXRoIjp7InBvaWQiOiJvcmctd1ZkY2xzZTNOOWlJak4xS0N4OVlMeHV4IiwidXNlcl9pZCI6InVzZXItM1FjM3pWcktOM05jelFZTFpNZ25ISW94In0sImlzcyI6Imh0dHBzOi8vYXV0aDAub3BlbmFpLmNvbS8iLCJzdWIiOiJ3aW5kb3dzbGl2ZXw4MGFjYTEyMTI5MWFlN2QzIiwiYXVkIjpbImh0dHBzOi8vYXBpLm9wZW5haS5jb20vdjEiLCJodHRwczovL29wZW5haS5vcGVuYWkuYXV0aDBhcHAuY29tL3VzZXJpbmZvIl0sImlhdCI6MTcwMDYxNjg5OSwiZXhwIjoxNzAxNDgwODk5LCJhenAiOiJUZEpJY2JlMTZXb1RIdE45NW55eXdoNUU0eU9vNkl0RyIsInNjb3BlIjoib3BlbmlkIGVtYWlsIHByb2ZpbGUgbW9kZWwucmVhZCBtb2RlbC5yZXF1ZXN0IG9yZ2FuaXphdGlvbi5yZWFkIG9yZ2FuaXphdGlvbi53cml0ZSBvZmZsaW5lX2FjY2VzcyJ9.Xrz12Ukb8ih5xQQiAOEt3SkAkyd0-zKTOz0XJoA3Novn8pMUsBrOM6dmEjO5er4RteNgxmNjPHzntLpmLQhWGrdeeNQqWGK2leRDvfp_gssk0IdUqClc1w0X4fALGHvDkL9rvimaZ6IHEOJz8G7dlEg0kXcFZBBcfbUvlBUlooh9WnJZgE525u8Q4OuOOeO0Ovx-2NbXbYVgRFvcaTHlV_B-tsHMtLF6wWglhblFonWu5ewpsjTAC4M1bpg-R2cHGPCtknCbNQtTszNmR0ngKZ9r6YYynSaNzrUl13yuBuomSB27BatDte5RQkwSl6QDLQLPD5qm9XHA_4IwYotZYA")
                .post(body)
                .build();

        // 发送请求并获取响应
        try (Response response = client.newCall(request).execute()) {
            System.out.println(response.body().string());
        }
    }
}
