package space.xiaocai.util

import java.io.File
import java.util.*

object PathUtil {


    // you should return your file root path
    fun getPath(): String {
        var path = "/media/xiaokun/Elements2"
        val osName = System.getProperty("os.name").lowercase(Locale.getDefault())
        if (osName.contains("win")) {
            LogUtil.logInfo("win")
            path = "G:\\"
        } else if (osName.contains("mac")) {
            LogUtil.logInfo("mac")
            path = "/Users/xiaokun_mac"
        } else if (osName.contains("nix") || osName.contains("nux") || osName.contains("aix")) {
            LogUtil.logInfo("linux")
            // 创建一个File对象来表示路径
            val dir = File(path)

            // 检查路径是否存在并且是一个目录
            if (dir.exists() && dir.isDirectory) {
                // 检查是否包含名为"ai"的文件夹
                val aiDir = File(dir, "ai")

                if (!aiDir.exists() || !aiDir.isDirectory) {
                    // 如果不存在"ai"文件夹，或者"ai"不是一个目录，将路径更改为"/media/xiaokun/Elements1"
                    path = "/media/xiaokun/Elements1"
                }
            } else {
                // 如果路径不存在或者不是一个目录，将路径更改为"/media/xiaokun/Elements1"
                path = "/media/xiaokun/Elements1"
            }
        } else {
            LogUtil.logInfo("unKnown sys os")
        }
        return path
    }
}