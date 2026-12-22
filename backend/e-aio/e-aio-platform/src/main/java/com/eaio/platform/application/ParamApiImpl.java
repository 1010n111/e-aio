package com.eaio.platform.application;

import java.util.List;
import java.util.Map;

import com.eaio.platform.api.ParamApi;
import com.eaio.platform.api.dto.ParamDTO;
import com.eaio.platform.api.dto.ParamSaveCmd;
import com.eaio.platform.application.param.ResolvedParam;
import com.eaio.platform.domain.param.ParamValueCodec;
import org.springframework.stereotype.Component;

@Component
public class ParamApiImpl implements ParamApi {

    private final ParamAppService service;

    public ParamApiImpl(ParamAppService service) {
        this.service = service;
    }

    @Override
    public ParamDTO get(String key) {
        return service.get(key);
    }

    @Override
    public int getInt(String key, int defaultValue) {
        ResolvedParam resolved = service.resolveOrDefault(key, String.valueOf(defaultValue));
        return ParamValueCodec.toInt(resolved.value(), key);
    }

    @Override
    public boolean getBool(String key, boolean defaultValue) {
        ResolvedParam resolved = service.resolveOrDefault(key, String.valueOf(defaultValue));
        return ParamValueCodec.toBool(resolved.value(), key);
    }

    @Override
    public String getString(String key, String defaultValue) {
        return service.resolveOrDefault(key, defaultValue).value();
    }

    @Override
    public List<ParamDTO> listByGroup(String paramGroup) {
        return service.listRowsByGroup(paramGroup);
    }

    @Override
    public Map<String, ParamDTO> getAll() {
        return service.getAll();
    }

    @Override
    public ParamDTO set(ParamSaveCmd cmd) {
        return service.setFromModule(cmd);
    }

    @Override
    public void refresh(String key) {
        service.refresh(key);
    }
}
