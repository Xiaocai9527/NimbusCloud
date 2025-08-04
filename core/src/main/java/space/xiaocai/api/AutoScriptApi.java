package space.xiaocai.api;

import space.xiaocai.annotations.RequestMapper;

public interface AutoScriptApi {

    @RequestMapper(value = "/rest/api/v1/refreshNotes", method = Enums.RequestMethod.POST)
    void refreshNotes();

}