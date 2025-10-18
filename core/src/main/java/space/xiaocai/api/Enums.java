package space.xiaocai.api;

public class Enums {

    public enum RequestMethod {
        GET,
        POST,
        PATCH
    }

    public enum RequestParams {
        REQUEST_BODY,
        REQUEST_PATH,
        REQUEST_QUERY,
        REQUEST_PART,
        // for netty channel cxt
        REQUEST_CONTEXT,
        // for netty request self
        REQUEST_SELF,
        IP_ADDRESS
    }

}
