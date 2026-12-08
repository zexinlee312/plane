/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.domain.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import so.plane.domain.entity.InstanceConfigurationEntity;
import so.plane.domain.repository.InstanceConfigurationRepository;

/**
 * Mirrors Plane's get_configuration_value() helper: checks DB instance_configurations first,
 * falling back to environment variables and explicit defaults.
 */
@Service
public class InstanceConfigService {

    private final InstanceConfigurationRepository repository;
    private final Environment environment;

    public InstanceConfigService(
            InstanceConfigurationRepository repository, Environment environment) {
        this.repository = repository;
        this.environment = environment;
    }

    public Map<String, String> getValues(Map<String, String> keysWithDefaults) {
        List<InstanceConfigurationEntity> dbConfigs =
                repository.findAllByKeyIn(keysWithDefaults.keySet());
        Map<String, String> dbMap = new HashMap<>();
        for (InstanceConfigurationEntity cfg : dbConfigs) {
            if (cfg.getValue() != null) {
                dbMap.put(cfg.getKey(), cfg.getValue());
            }
        }
        Map<String, String> result = new HashMap<>();
        for (Map.Entry<String, String> entry : keysWithDefaults.entrySet()) {
            String key = entry.getKey();
            String val = dbMap.get(key);
            if (val == null) {
                val = environment.getProperty(key);
            }
            if (val == null) {
                val = entry.getValue();
            }
            result.put(key, val);
        }
        return result;
    }

    public String getValue(String key, String defaultValue) {
        return getValues(Map.of(key, defaultValue == null ? "" : defaultValue)).get(key);
    }

    public boolean isEnabled(String key, boolean defaultValue) {
        String val = getValue(key, defaultValue ? "1" : "0");
        return "1".equals(val) || "true".equalsIgnoreCase(val);
    }
}
