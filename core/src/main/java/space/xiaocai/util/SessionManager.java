package space.xiaocai.util;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class SessionManager {

    // 使用 ConcurrentHashMap 保证线程安全
    // Key: Session ID, Value: 用户名
    private static final Map<String, String> sessionStore = new ConcurrentHashMap<>();

    /**
     * 创建一个新的 Session
     * @param username 用户名
     * @return Session ID
     */
    public static String createSession(String username) {
        String sessionId = UUID.randomUUID().toString();
        sessionStore.put(sessionId, username);
        LogUtil.logInfo("Session created for user: %s, sessionId: %s", username, sessionId);
        return sessionId;
    }

    /**
     * 根据 Session ID 获取用户名
     * @param sessionId Session ID
     * @return 如果 Session 有效则返回用户名，否则返回 null
     */
    public static String getUsernameForSession(String sessionId) {
        if (sessionId == null || sessionId.isEmpty()) {
            return null;
        }
        return sessionStore.get(sessionId);
    }

    /**
     * 移除 Session (用于登出)
     * @param sessionId Session ID
     */
    public static void removeSession(String sessionId) {
        if (sessionId != null) {
            String removedUser = sessionStore.remove(sessionId);
            if (removedUser != null) {
                LogUtil.logInfo("Session removed for user: %s, sessionId: %s", removedUser, sessionId);
            }
        }
    }

    /**
     * 检查 Session 是否有效
     * @param sessionId Session ID
     * @return 如果有效返回 true, 否则 false
     */
    public static boolean isSessionValid(String sessionId) {
        return getUsernameForSession(sessionId) != null;
    }
}
