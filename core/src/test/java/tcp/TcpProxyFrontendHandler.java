package tcp;

import io.netty.bootstrap.Bootstrap;
import io.netty.buffer.Unpooled;
import io.netty.channel.*;
import org.jetbrains.annotations.NotNull;
import space.xiaocai.util.LogUtil;

public class TcpProxyFrontendHandler extends ChannelInboundHandlerAdapter {

    private final String mRemoteHost;
    private final int mRemotePort;

    private Channel mOutboundChannel;

    public TcpProxyFrontendHandler(String remoteHost, int remotePort) {
        mRemoteHost = remoteHost;
        mRemotePort = remotePort;
    }

    @Override
    public void channelActive(@NotNull ChannelHandlerContext ctx) throws Exception {
        LogUtil.logInfo("TcpProxyFrontendHandler channel active");
        Channel inboundChannel = ctx.channel();
        if (mOutboundChannel == null || !mOutboundChannel.isActive()) {
            Bootstrap bootstrap = new Bootstrap();
            bootstrap.group(inboundChannel.eventLoop())
                    .channel(ctx.channel().getClass())
                    .handler(new TcpProxyBackendHandler(inboundChannel))
                    .option(ChannelOption.AUTO_READ, false);
            ChannelFuture f = bootstrap.connect(mRemoteHost, mRemotePort);
            mOutboundChannel = f.channel();
            f.addListener((ChannelFutureListener) future -> {
                if (future.isSuccess()) {
                    // 连接成功时，开始读取数据
                    LogUtil.logInfo("connect 8080 success");
                    inboundChannel.read();
                } else {
                    // 连接失败时，关闭连接
                    inboundChannel.close();
                }
            });
        }

    }

    @Override
    public void channelRead(final ChannelHandlerContext ctx, Object msg) throws Exception {
        // 这里的 channelRead 读取的 client 传来的数据
        // client 传来的数据, 写给 mOutBoundChannel 通道
        // mOutBoundChannel 通道是 proxy 连接到 real remote 的通道
        // 所以这里相当于把 client 传来的数据透传给 real remote
        // 所以这里 write success 后, 假设这是一个 http 请求, 那么这个请求会被转发到 real remote server 上
        // 所以会触发 BackendHandler 的 channelRead 回调, 你可以把这里类比为 okhttp 发送了一个 http request 请求
        LogUtil.logInfo("TcpProxyFrontendHandler channel read msg:%s", msg);
        if (mOutboundChannel != null && mOutboundChannel.isActive()) {
            mOutboundChannel.writeAndFlush(msg).addListener((ChannelFutureListener) future -> {
                if (future.isSuccess()) {
                    LogUtil.logInfo("TcpProxyFrontendHandler channel read write success");
                    // 写入数据成功时，继续读取数据
                    ctx.channel().read();
                } else {
                    future.channel().close();
                }
            });
        }
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) {
        if (mOutboundChannel != null) {
            closeOnFlush(mOutboundChannel);
        }
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        cause.printStackTrace();
        closeOnFlush(ctx.channel());
    }

    /**
     * Closes the specified channel after all queued write requests are flushed.
     */
    static void closeOnFlush(Channel ch) {
        if (ch.isActive()) {
            ch.writeAndFlush(Unpooled.EMPTY_BUFFER).addListener(ChannelFutureListener.CLOSE);
        }
    }

}
