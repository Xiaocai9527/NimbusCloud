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
        LogUtil.logInfo("server 4993 receive msg from client 4993:%s", TcpProxyBackendHandler.msg2Str(msg));
        if (handler5050 != null) {
            handler5050.writeAndFlush(msg);
        }
    }

    public void writeAndFlush(Object msg) {
        if (channel != null && channel.isActive()) {
            LogUtil.logInfo("server 4993 write msg to client 4993 :%s", TcpProxyBackendHandler.msg2Str(msg));
            ChannelFuture channelFuture = channel.writeAndFlush(msg).addListener(new ChannelFutureListener() {
                @Override
                public void operationComplete(@NotNull ChannelFuture channelFuture) throws Exception {
                    if (channelFuture.isSuccess()) {
                        LogUtil.logInfo("成功,把数据返回给连接 4993 端口的client");
                        //ctx.channel().read();
                    } else {

                    }
                }
            });
            if (TcpProxyBackendHandler.isUnauthorizedResponse(msg)) {
                channelFuture.addListener(ChannelFutureListener.CLOSE);
            }
            //channelFuture.addListener(ChannelFutureListener.CLOSE);
        }
    }

    public void setHandler(Handler5050 handler5050) {
        this.handler5050 = handler5050;
    }
}
