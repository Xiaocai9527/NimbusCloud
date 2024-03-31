package tcp;

import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import org.jetbrains.annotations.NotNull;
import space.xiaocai.util.LogUtil;

public class TcpServer {
    private NioEventLoopGroup boss;
    private NioEventLoopGroup worker;
    private ServerBootstrap bootstrap;
    private ServerBootstrap bootstrap1;
    private Handler4993 handler4993;
    private Handler5050 handler5050;


    public TcpServer() {

    }


    public void start() {
        try {
            boss = new NioEventLoopGroup(1);
            worker = new NioEventLoopGroup();

            bootstrap = new ServerBootstrap();
            handler4993 = new Handler4993();
            handler5050 = new Handler5050(handler4993);
            handler4993.setHandler(handler5050);
            bootstrap.group(boss, worker)
                    .channel(NioServerSocketChannel.class)
                    .childHandler(new ChannelInitializer<SocketChannel>() {

                        @Override
                        protected void initChannel(@NotNull SocketChannel channel) throws Exception {
                            channel.pipeline().addLast(handler4993);
                        }
                    });
//                    .childOption(ChannelOption.AUTO_READ, false);
            bootstrap1 = new ServerBootstrap();
            bootstrap1.group(boss,worker)
                    .channel(NioServerSocketChannel.class)
                    .childHandler(new ChannelInitializer<SocketChannel>() {
                        @Override
                        protected void initChannel(@NotNull SocketChannel ch) throws Exception {
                            ch.pipeline().addLast(handler5050);
                        }
                    });


            ChannelFuture f = bootstrap.bind(4993).sync();
            ChannelFuture future = bootstrap1.bind(5050).sync();
            LogUtil.logInfo("server start..., port:%d,port2:%d", 4993, 5050);
            // closeFuture return ChannelFuture, when channel is closed, notify
            // sync, wait for this future until it is done
            f.channel().closeFuture().sync();
            future.channel().closeFuture().sync();
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        } finally {
            stop();
        }
    }


    public void stop() {
        boss.shutdownGracefully();
        worker.shutdownGracefully();
    }

    public static void main(String[] args) {
        new TcpServer().start();
    }

}
