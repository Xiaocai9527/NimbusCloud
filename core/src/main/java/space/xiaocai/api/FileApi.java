package space.xiaocai.api;

import space.xiaocai.annotations.Async;
import space.xiaocai.annotations.RequestMapper;
import space.xiaocai.annotations.RequestPart;
import space.xiaocai.annotations.RequestQuery;
import space.xiaocai.data.FileInfo;
import space.xiaocai.data.FileUploadResult;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.Map;

public interface FileApi {

    /**
     * 上传日志文件到 c_logs/ 目录
     * 使用multipart/form-data格式接收文件上传
     * 客户端需要发送包含文件和MD5校验值的multipart请求
     *
     * @param multipartData 包含文件上传数据和附加参数的multipart数据
     * @return 上传结果
     */
    @RequestMapper(value = "/rest/api/v1/uploadLogFile", method = Enums.RequestMethod.POST)
    FileUploadResult uploadLogFile(@Nonnull @RequestPart Map<String, Object> multipartData);

    /**
     * 获取指定路径下的文件和文件夹列表
     * @param path 相对路径
     * @return 文件信息列表
     */
    @RequestMapper(value = "/api/files/list", method = Enums.RequestMethod.GET)
    List<FileInfo> listFiles(@RequestQuery String path);

    /**
     * 上传文件到指定目录
     * @param multipartData 包含文件和路径的 multipart 数据
     * @return 上传结果
     */
    @RequestMapper(value = "/api/files/upload", method = Enums.RequestMethod.POST)
    FileUploadResult uploadFiles(@Nonnull @RequestPart Map<String, Object> multipartData);

    /**
     * 全局搜索文件
     * @param query 搜索关键词
     * @return 搜索结果列表
     */
    //@Async
    @RequestMapper(value = "/api/files/search", method = Enums.RequestMethod.GET)
    List<FileInfo> searchFiles(@RequestQuery String query);
}
