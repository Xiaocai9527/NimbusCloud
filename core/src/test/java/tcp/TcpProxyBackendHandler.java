package tcp;

import io.netty.buffer.ByteBuf;
import io.netty.channel.*;
import io.netty.util.CharsetUtil;
import org.jetbrains.annotations.NotNull;
import space.xiaocai.util.LogUtil;

/**
 * 这个 handler 是一个 client handler, 用来接收从 real server 中返回的数据
 * 注意 ChannelHandlerContext writeAndFlush 和 Channel writeAndFlush 的区别:
 * channel writeAndFlush 会直接把数据送到 pipeLine 的最尾端, 也就是说不经过其他的 handler 直接发送数据给远端
 * 而 context writeAndFlush 是从当前的 handler 执行, 紧接着往下一个 handler 传递, 直到最后一个
 * 正常情况下 context 使用比较多, 而这里是纯 tcp 代理, 所以这里是直接使用 channel 即可, 否则应该传递一个
 * ChannelHandlerContext 构造参数进来
 */
public class TcpProxyBackendHandler extends ChannelInboundHandlerAdapter {

    private final Channel mInboundChannel;


    public TcpProxyBackendHandler(Channel channel) {
        mInboundChannel = channel;
    }

    @Override
    public void channelActive(@NotNull ChannelHandlerContext ctx) throws Exception {
        LogUtil.logInfo("TcpProxyBackendHandler channel active");
        ctx.read();
    }

    @Override
    public void channelRead(@NotNull ChannelHandlerContext ctx, @NotNull Object msg) throws Exception {
        // 这里的 channelRead 是 real server 返回的数据, 比如 8080 端口返回的数据
        // 此时这里的数据是你真正想要得到的数据, 那么你需要把这个数据回传给最早的通道, 也就是 mInboundChannel
        // mInboundChannel 是一个 server 的channel , 调用 writeAndFlush 会直接把数据写入通道返回给最早的 client
        // 这个 client 可以简单认为是一个浏览器或者终端等, 此时会接受到真正的数据, 比如 8080 端口的数据, 并且刷新页面
        LogUtil.logInfo("TcpProxyBackendHandler channel read Server responded with message:%s", msg2Str(msg));
        //LogUtil.logInfo("msg is 401:%b", isUnauthorizedResponse(msg));
        if (mInboundChannel != null) {
            LogUtil.logInfo("写回给 6060 端口连接");
            mInboundChannel.writeAndFlush(msg).addListener(new ChannelFutureListener() {
                @Override
                public void operationComplete(@NotNull ChannelFuture channelFuture) throws Exception {
                    if (channelFuture.isSuccess()) {
                        LogUtil.logInfo("写回给 6060 端口连接成功");
                        // 接收远程服务器数据成功时，继续读取数据
                        ctx.channel().read();
                    } else {
                        LogUtil.logInfo("TcpProxyBackendHandler operation close");
                        channelFuture.channel().close();
                    }
                }
            });
        }
    }

    public static boolean isUnauthorizedResponse(Object msg) {
        if (msg instanceof ByteBuf) {
            ByteBuf buf = (ByteBuf) msg;
            String response = buf.toString(CharsetUtil.UTF_8); // 将ByteBuf转换为字符串
            //LogUtil.logInfo("response:%s", response);
            // 根据服务器的响应格式，这里需要对照实际情况进行调整
            return response.contains("401");
        }
        return false;
    }

    public static String msg2Str(Object msg) {
        if (msg instanceof ByteBuf) {
            ByteBuf buf = (ByteBuf) msg;
            return buf.toString(CharsetUtil.UTF_8);
        }
        return "";
    }

    @Override
    public void channelInactive(@NotNull ChannelHandlerContext ctx) throws Exception {
        LogUtil.logInfo("TcpProxyBackendHandler channelInactive");
        super.channelInactive(ctx);
        if (mInboundChannel != null) {
            TcpProxyFrontendHandler.closeOnFlush(mInboundChannel);
        }
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        LogUtil.logInfo("TcpProxyBackendHandler exceptionCaught:%s", cause);
        cause.printStackTrace();
        TcpProxyFrontendHandler.closeOnFlush(ctx.channel());
    }
}
