package space.xiaocai.api;

import space.xiaocai.api.Enums;
import space.xiaocai.annotations.RequestMapper;
import space.xiaocai.data.MusicList;

public interface MediaApi {
    
    @RequestMapper(value = "/rest/api/v1/musicList", method = Enums.RequestMethod.GET)
    MusicList getMusicList();
}