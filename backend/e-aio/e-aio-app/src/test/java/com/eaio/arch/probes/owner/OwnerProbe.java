package com.eaio.arch.probes.owner;

import com.eaio.arch.probes.internal.InternalProbe;

public class OwnerProbe {

    private final InternalProbe dependency = new InternalProbe();

    public String value() {
        return dependency.value();
    }
}
