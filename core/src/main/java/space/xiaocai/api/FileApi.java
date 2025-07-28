package space.xiaocai.api;

import space.xiaocai.annotations.RequestMapper;
import space.xiaocai.annotations.RequestPart;
import space.xiaocai.api.Enums;
import space.xiaocai.data.FileUploadResult;

import javax.annotation.Nonnull;
import java.util.Map;

public interface FileApi {
    
    /**
     * 上传日志文件到 c_logs/ 目录
     * 使用multipart/form-data格式接收文件上传
     * 客户端需要发送包含文件和MD5校验值的multipart请求
     * @param multipartData 包含文件上传数据和附加参数的multipart数据
     * @return 上传结果
     */
    @RequestMapper(value = "/rest/api/v1/uploadLogFile", method = Enums.RequestMethod.POST)
    FileUploadResult uploadLogFile(@Nonnull @RequestPart Map<String, Object> multipartData);
}