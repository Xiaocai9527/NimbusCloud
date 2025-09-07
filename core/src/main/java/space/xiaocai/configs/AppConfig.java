package space.xiaocai.configs;

import space.xiaocai.util.LogUtil;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;

public class AppConfig {

    private static final String CONFIG_FILE_NAME = "config.properties";
    private static final String USER_PREFIX = "user.";
    private static final Map<String, String> users = new ConcurrentHashMap<>();

    private static class AppConfigHolder {
        private static final AppConfig instance = new AppConfig();
    }

    private final Properties properties;

    public static AppConfig getInstance() {
        return AppConfigHolder.instance;
    }

    private AppConfig() {
        properties = new Properties();
        try (FileInputStream input = new FileInputStream(CONFIG_FILE_NAME)) {
            properties.load(input);
            loadUsers();
        } catch (IOException e) {
            LogUtil.logInfo("AppConfig load error:%s", e);
        }
    }

    private void loadUsers() {
        for (String propertyName : properties.stringPropertyNames()) {
            if (propertyName.startsWith(USER_PREFIX)) {
                String username = propertyName.substring(USER_PREFIX.length());
                String password = properties.getProperty(propertyName);
                users.put(username, password);
                LogUtil.logInfo("Loaded user: %s", username);
            }
        }
    }

    public static boolean isValidUser(String username, String password) {
        if (username == null || password == null) {
            return false;
        }
        String storedPassword = users.get(username);
        return storedPassword != null && storedPassword.equals(password);
    }

    public String getChatKey() {
        return properties.getProperty("chat_key");
    }

    public void setChatKey(String chatKey) {
        properties.setProperty("chat_key", chatKey);
        updatePropertiesFile();
    }

    private void updatePropertiesFile() {
        try (FileOutputStream fileOutputStream = new FileOutputStream(CONFIG_FILE_NAME)) {
            properties.store(fileOutputStream, null);
        } catch (IOException e) {
            LogUtil.logInfo("updatePropertiesFile error:%s", e);
        }
    }

    public String getChatUrl() {
        return properties.getProperty("chat_url");
    }

    public String getChatUrlStandby() {
        return properties.getProperty("chat_url_standby");
    }

    public String getUpdateTokenUrl() {
        return properties.getProperty("update_token_url");
    }

    public String getAuthorization() {
        return properties.getProperty("authorization");
    }

    public String getJdbcUrl() {
        return properties.getProperty("jdbc_url");
    }

    public String getSqlUserName() {
        return properties.getProperty("sql_user_name");
    }

    public String getSqlPwd() {
        return properties.getProperty("sql_pwd");
    }

    public String getWebName() {
        return properties.getProperty("web_name");
    }

    public String getWebPwd() {
        return properties.getProperty("web_pwd");
    }

}
