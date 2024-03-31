package tcp;

import io.netty.channel.*;
import org.jetbrains.annotations.NotNull;
import space.xiaocai.util.LogUtil;

@ChannelHandler.Sharable
public class Handler4993 extends ChannelInboundHandlerAdapter {


    private Channel channel;
    private Handler5050 handler5050;

    public Handler4993() {
    }

    @Override
    public void channelActive(@NotNull ChannelHandlerContext ctx) throws Exception {
        channel = ctx.channel();
    }

    @Override
    public void channelRead(@NotNull ChannelHandlerContext ctx, @NotNull Object msg) throws Exception {
        if (handler5050 != null) {
            handler5050.writeAndFlush(msg);
        }
    }

    public void writeAndFlush(Object msg) {
        if (channel != null && channel.isActive()) {
            channel.writeAndFlush(msg).addListener(new ChannelFutureListener() {
                @Override
                public void operationComplete(@NotNull ChannelFuture channelFuture) throws Exception {
                    if (channelFuture.isSuccess()) {
                        LogUtil.logInfo("成功,把数据返回给连接 4993 端口的client");
                        //ctx.channel().read();
                    } else {

                    }
                }
            });
        }
    }

    public void setHandler(Handler5050 handler5050) {
        this.handler5050 = handler5050;
    }
}
