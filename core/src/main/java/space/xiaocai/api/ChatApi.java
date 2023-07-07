package space.xiaocai.api;

import space.xiaocai.data.ChatRequest;
import space.xiaocai.data.ChatResponse;

public interface ChatApi extends Api {

    @RequestMapper(value = "/rest/api/v1/chat/completions", method = Enums.RequestMethod.POST)
    ChatResponse chat(@RequestBody ChatRequest chatRequest);

}
