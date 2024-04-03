package tcp;

import io.netty.bootstrap.Bootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.codec.string.StringDecoder;
import io.netty.handler.codec.string.StringEncoder;
import org.jetbrains.annotations.NotNull;
import space.xiaocai.util.LogUtil;

import java.util.concurrent.TimeUnit;

public class NettyClient {

    public static void main(String[] args) {
        final EventLoopGroup group = new NioEventLoopGroup();
        try {
            final Bootstrap bootstrap = new Bootstrap();
            bootstrap.group(group)
                    .channel(NioSocketChannel.class)
                    .option(ChannelOption.SO_KEEPALIVE, true)
                    .handler(new ChannelInitializer<SocketChannel>() {
                        @Override
                        protected void initChannel(@NotNull SocketChannel ch) {
                            ch.pipeline().addLast(new CustomClientHandler());
                        }
                    });

            // 尝试重新连接的方法
            doConnect(bootstrap, "localhost", 4993);

        } catch (Exception e) {
            e.printStackTrace();
            LogUtil.logInfo("netty client error:%s", e);
        } finally {
            // 注释掉或者删除以下行
            // group.shutdownGracefully();
            LogUtil.logInfo("netty client ready to shutdown");
        }
    }

    /**
     * 尝试连接服务器，连接关闭时再次尝试。
     */
    private static void doConnect(Bootstrap bootstrap, String host, int port) {
        ChannelFuture future = bootstrap.connect(host, port);
        future.addListener(new ChannelFutureListener() {
            @Override
            public void operationComplete(@NotNull ChannelFuture futureListener) {
                if (futureListener.isSuccess()) {
                    LogUtil.logInfo("Connected to server.");
                    futureListener.channel().closeFuture().addListener((ChannelFutureListener) future -> {
                        LogUtil.logInfo("Connection lost. Reconnecting...");
                        doConnect(bootstrap, host, port);
                    });
                } else {
                    LogUtil.logInfo("Failed to connect to server. Will try again...");
                    futureListener.channel().eventLoop().schedule(() -> doConnect(bootstrap, host, port), 2, TimeUnit.SECONDS);
                }
            }
        });
    }

    public static class CustomClientHandler extends ChannelInboundHandlerAdapter {

        Channel mOutboundChannel;

        @Override
        public void channelActive(@NotNull ChannelHandlerContext ctx) {
            // Send a message to the server once connected
            //ctx.writeAndFlush("Hello from the Netty client!\n");
            if (mOutboundChannel == null || !mOutboundChannel.isActive()) {
                Channel inboundChannel = ctx.channel();
                Bootstrap bootstrap = new Bootstrap();
                bootstrap.group(inboundChannel.eventLoop())
                        .channel(inboundChannel.getClass())
                        .handler(new TcpProxyBackendHandler(inboundChannel))
                        .option(ChannelOption.AUTO_READ, false);
                ChannelFuture f = bootstrap.connect("127.0.0.1", 8080);
                mOutboundChannel = f.channel();
                f.addListener((ChannelFutureListener) future -> {
                    if (future.isSuccess()) {
                        // 连接成功时，开始读取数据
                        LogUtil.logInfo("connect 8080 success");
                        inboundChannel.read();
                    } else {
                        LogUtil.logInfo("connect 8080 close");
                        // 连接失败时，关闭连接
                        inboundChannel.close();
                    }
                });
            }
        }

        @Override
        public void channelRead(@NotNull ChannelHandlerContext ctx, @NotNull Object msg) {
            // Handle the received message
            System.out.println("client 4993 receive server 4993 responded with message: " + TcpProxyBackendHandler.msg2Str(msg));
            boolean unauthorizedResponse = TcpProxyBackendHandler.isUnauthorizedResponse(msg);
            if (mOutboundChannel != null && mOutboundChannel.isActive()) {
                ChannelFuture channelFuture = mOutboundChannel.writeAndFlush(msg).addListener((ChannelFutureListener) future -> {
                    if (future.isSuccess()) {
                        LogUtil.logInfo("client 4993 write msg to 8080 success");
                        // 写入数据成功时，继续读取数据
                        ctx.channel().read();
                    } else {
                        LogUtil.logInfo("netty client channel close");
                        future.channel().close();
                    }
                });
//                if (unauthorizedResponse) {
//                    channelFuture.addListener(ChannelFutureListener.CLOSE);
//                }
            }
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            // Log and close the connection on exception
            cause.printStackTrace();
            LogUtil.logInfo("exceptionCaught:%s", cause);
            ctx.close();
        }
    }
}
