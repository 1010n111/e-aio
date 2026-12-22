package com.eaio.platform.api;

import java.util.List;
import java.util.Map;

import com.eaio.platform.api.dto.ParamDTO;
import com.eaio.platform.api.dto.ParamSaveCmd;

public interface ParamApi {

    ParamDTO get(String key);

    int getInt(String key, int defaultValue);

    boolean getBool(String key, boolean defaultValue);

    String getString(String key, String defaultValue);

    List<ParamDTO> listByGroup(String paramGroup);

    Map<String, ParamDTO> getAll();

    ParamDTO set(ParamSaveCmd cmd);

    void refresh(String key);
}
