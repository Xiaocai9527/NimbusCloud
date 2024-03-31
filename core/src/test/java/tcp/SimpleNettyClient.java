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

public class SimpleNettyClient {

    public static void main(String[] args) throws InterruptedException {
        // Configure the client
        EventLoopGroup group = new NioEventLoopGroup();
        try {
            Bootstrap bootstrap = new Bootstrap()
                    .group(group)
                    .channel(NioSocketChannel.class)
                    .option(ChannelOption.SO_KEEPALIVE, true)
//                    .handler(new TcpProxyBackendHandler(null))
                    .handler(new ChannelInitializer<SocketChannel>() {
                        @Override
                        public void initChannel(SocketChannel ch) throws Exception {
                            // Add handlers here
                            ch.pipeline().addLast(new StringDecoder(), new StringEncoder(), new TcpProxyBackendHandlerCopy());
                        }
                    });

            // Start the client
            ChannelFuture f = bootstrap.connect("localhost", 8080);
            f.addListener(new ChannelFutureListener() {
                @Override
                public void operationComplete(@NotNull ChannelFuture channelFuture) throws Exception {
                    if (channelFuture.isSuccess()) {
                        LogUtil.logInfo("connect 8080 success...");
                    } else {
                        LogUtil.logInfo("connect 8080 failed...");
                    }
                }
            });

            // Wait until the connection is closed
            //f.channel().closeFuture().sync();
        } finally {
            // Shut down the event loop to terminate all threads
            //group.shutdownGracefully();
        }
    }

    public static class SimpleClientHandler extends SimpleChannelInboundHandler<String> {
        @Override
        protected void channelRead0(ChannelHandlerContext ctx, String msg) throws Exception {
            System.out.println("Server responded with message: " + msg);
        }

        @Override
        public void channelActive(ChannelHandlerContext ctx) {
            // Send a message to the server once connected
            ctx.writeAndFlush("Hello from the Netty client!\n");
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            // Close the connection when an exception is raised
            cause.printStackTrace();
            ctx.close();
        }
    }

    public static class TcpProxyBackendHandlerCopy extends ChannelInboundHandlerAdapter {


        @Override
        public void channelActive(@NotNull ChannelHandlerContext ctx) throws Exception {
            //super.channelActive(ctx);
            ctx.writeAndFlush("Hello from the Netty client!\n");
        }

        @Override
        public void channelRead(@NotNull ChannelHandlerContext ctx, @NotNull Object msg) throws Exception {
            //super.channelRead(ctx, msg);
            System.out.println("Server responded with message: " + msg);
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
            LogUtil.logInfo("exceptionCaught");
            super.exceptionCaught(ctx, cause);
        }
    }

    public static class CustomClientHandler extends ChannelInboundHandlerAdapter {

        @Override
        public void channelActive(ChannelHandlerContext ctx) {
            // Send a message to the server once connected
            ctx.writeAndFlush("Hello from the Netty client!\n");
        }

        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) {
            // Handle the received message
            System.out.println("Server responded with message: " + msg);
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            // Log and close the connection on exception
            cause.printStackTrace();
            ctx.close();
        }
    }
}
