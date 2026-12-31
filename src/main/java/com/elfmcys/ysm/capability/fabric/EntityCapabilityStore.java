package com.elfmcys.ysm.capability.fabric;

import java.util.Map;

/**
 * Implemented by EntityCapabilityMixin, holding the capability instance map on the entity
 */
public interface EntityCapabilityStore {
    Map<YsmCapability<?>, Object> ysm$capabilityMap();
}
