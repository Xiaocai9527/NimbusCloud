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

public class TcpProxy {

    private final int mLocalPort;
    private final String mRemoteHost;
    private final int mRemotePort;
    private NioEventLoopGroup boss;
    private NioEventLoopGroup worker;
    private ServerBootstrap bootstrap;

    public TcpProxy(int localPort, String remoteHost, int remotePort) {
        this.mLocalPort = localPort;
        this.mRemoteHost = remoteHost;
        this.mRemotePort = remotePort;
    }

    public void start() {
        try {
            boss = new NioEventLoopGroup(1);
            worker = new NioEventLoopGroup();

            bootstrap = new ServerBootstrap();
            bootstrap.group(boss, worker)
                    .channel(NioServerSocketChannel.class)
                    .childHandler(new ChannelInitializer<SocketChannel>() {

                        @Override
                        protected void initChannel(@NotNull SocketChannel channel) throws Exception {
                            channel.pipeline().addLast(new TcpProxyFrontendHandler(mRemoteHost, mRemotePort));
                        }
                    })
                    .childOption(ChannelOption.AUTO_READ, false);
            ;
            ChannelFuture f = bootstrap.bind(mLocalPort).sync();
            LogUtil.logInfo("server start..., port:%d", mLocalPort);
            // closeFuture return ChannelFuture, when channel is closed, notify
            // sync, wait for this future until it is done
            f.channel().closeFuture().sync();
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
        TcpProxy tcpProxy = new TcpProxy(6060, "127.0.0.1", 8080);
        tcpProxy.start();
    }

}
