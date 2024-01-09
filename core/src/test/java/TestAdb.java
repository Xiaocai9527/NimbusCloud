import com.tananaev.adblib.AdbBase64;
import com.tananaev.adblib.AdbConnection;
import com.tananaev.adblib.AdbCrypto;
import com.tananaev.adblib.AdbStream;
import org.apache.commons.math3.analysis.function.Log;
import space.xiaocai.util.LogUtil;

import java.io.IOException;
import java.net.Socket;
import java.nio.charset.Charset;
import java.security.NoSuchAlgorithmException;

public class TestAdb {


    public static void main(String[] args) throws IOException, InterruptedException, NoSuchAlgorithmException {
        Socket socket = new Socket("49.235.104.167", 5353); // put phone IP address here

        LogUtil.logInfo("socket:%s", socket);
        AdbCrypto crypto = AdbCrypto.generateAdbKeyPair(new AdbBase64() {
            @Override
            public String encodeToString(byte[] data) {
                String s = new String(data);
                LogUtil.logInfo("encodeToString s:%s", s);
                return s;
            }
        });

        AdbConnection connection = AdbConnection.create(socket, crypto);
        LogUtil.logInfo("connection:%s, start connect", connection);
        connection.connect();
        LogUtil.logInfo("connect success");
        AdbStream stream = connection.open("shell:logcat");

        LogUtil.logInfo("stream:%s", new String(stream.read()));
    }

}
