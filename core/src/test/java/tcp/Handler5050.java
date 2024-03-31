package tcp;

import io.netty.channel.*;
import org.jetbrains.annotations.NotNull;
import space.xiaocai.util.LogUtil;

@ChannelHandler.Sharable
public class Handler5050 extends ChannelInboundHandlerAdapter {

    private final Handler4993 handler4993;
    private Channel channel;

    public Handler5050(Handler4993 handler4993) {
        this.handler4993 = handler4993;
    }

    @Override
    public void channelActive(@NotNull ChannelHandlerContext ctx) throws Exception {
        LogUtil.logInfo("5050 channel active");
        channel = ctx.channel();
    }

    @Override
    public void channelRead(@NotNull ChannelHandlerContext ctx, @NotNull Object msg) throws Exception {
        LogUtil.logInfo("5050 channel read msg:%s", msg);
        handler4993.writeAndFlush(msg);
    }


    public void writeAndFlush(Object msg) {
        if (channel != null && channel.isActive()) {
            channel.writeAndFlush(msg).addListener(new ChannelFutureListener() {
                @Override
                public void operationComplete(@NotNull ChannelFuture channelFuture) throws Exception {
                    if (channelFuture.isSuccess()) {
                        LogUtil.logInfo("成功,把数据返回给连接 5050 端口的浏览器");
                        //ctx.channel().read();
                    } else {

                    }
                }
            });
        }
    }
}
