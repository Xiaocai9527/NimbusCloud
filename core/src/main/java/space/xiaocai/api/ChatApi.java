package space.xiaocai.api;

import java.util.List;

import javax.annotation.Nonnull;

import io.netty.channel.ChannelHandlerContext;
import space.xiaocai.annotations.Async;
import space.xiaocai.annotations.RequestBody;
import space.xiaocai.annotations.RequestContext;
import space.xiaocai.annotations.RequestMapper;
import space.xiaocai.annotations.RequestQuery;
import space.xiaocai.data.ChatClearRequest;
import space.xiaocai.data.ChatCount;
import space.xiaocai.data.ChatMessage;
import space.xiaocai.data.ChatRealRequest;
import space.xiaocai.data.ChatRealResponse;
import space.xiaocai.data.ChatRequest;
import space.xiaocai.data.ChatResponse;
import space.xiaocai.data.ChatToken;

public interface ChatApi {

    @Async
    @RequestMapper(value = "/v1/chat/completions", method = Enums.RequestMethod.POST)
    ChatRealResponse proxyChat(@RequestBody ChatRealRequest chatRealRequest);

    @Async
    @RequestMapper(value = "/rest/api/v1/chat/completions", method = Enums.RequestMethod.POST)
    ChatResponse chat(@RequestBody ChatRequest chatRequest);

    @Async
    @RequestMapper(value = "/rest/api/v2/chat/completions", method = Enums.RequestMethod.POST)
    ChatResponse chatStream(@Nonnull @RequestBody ChatRequest chatRequest);

    @Async
    @RequestMapper(value = "/rest/api/v3/chat/completions", method = Enums.RequestMethod.POST)
    ChatResponse chatStreamCopy(@Nonnull @RequestBody ChatRequest chatRequest);

    @Async
    @RequestMapper(value = "/rest/api/v4/chat/completions", method = Enums.RequestMethod.GET)
    ChatResponse chatStreamDiscord(@Nonnull @RequestQuery String prompt,
                                   @Nonnull @RequestContext ChannelHandlerContext context);

    @Async
    @RequestMapper(value = "/rest/api/v5/chat/completions", method = Enums.RequestMethod.POST)
    ChatResponse cozeStream(@Nonnull @RequestBody ChatRequest chatRequest);

    @RequestMapper(value = "/rest/api/v1/admin/tokens", method = Enums.RequestMethod.POST)
    void updateToken(@RequestBody ChatToken tokens);

    @RequestMapper(value = "/rest/api/v1/admin/addToken", method = Enums.RequestMethod.POST)
    void addToken(@RequestBody String token);

    @RequestMapper(value = "/rest/api/v1/updateClashSubs", method = Enums.RequestMethod.POST)
    void updateClashSubs(@RequestBody String subs);

    @RequestMapper(value = "/rest/api/v1/clearChats", method = Enums.RequestMethod.POST)
    void clearChat(@RequestBody ChatClearRequest chatClearRequest);

    @RequestMapper(value = "/rest/api/v1/addMessage", method = Enums.RequestMethod.POST)
    void addMessage(@RequestBody @Nonnull ChatMessage chatMessage);

    @RequestMapper(value = "/rest/api/v1/todayChatList")
    List<ChatResponse> getChatListToday();

    @RequestMapper(value = "/rest/api/v1/todayChatListSize")
    ChatCount getChatListSizeToday();

    @RequestMapper(value = "/rest/api/v1/historyChatList")
    List<ChatResponse> getChatListHistory();

    @Async
    @RequestMapper(value = "/rest/api/v6/chat/completions", method = Enums.RequestMethod.POST)
    ChatResponse proxyChatCompletions(@Nonnull @RequestBody String body, @Nonnull @RequestContext ChannelHandlerContext context);
}
