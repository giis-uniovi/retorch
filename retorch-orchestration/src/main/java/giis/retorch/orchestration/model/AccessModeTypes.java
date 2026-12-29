/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration.model;

import java.util.Objects;

/**
 * The {@code AccessModeTypes} class is used as AccessMode parser for given a string representation of a RETORCH access mode (i.e:
 * READONLY,READWRITE...) convert it into the proper enumeration.
 */
public class AccessModeTypes {

    public enum type {READONLY, READWRITE, WRITEONLY, DYNAMIC, NOACCESS}

    private final String accessStringType;

    private final type accessModeType;

    public AccessModeTypes(String typeOfAccess) {
        this.accessStringType = typeOfAccess;
        this.accessModeType = typeOf(typeOfAccess);
    }

    /** @return the type with that name, or null if there is none */
    private static type typeOf(String name) {
        for (type candidate : type.values()) {
            if (candidate.name().equals(name)) {
                return candidate;
            }
        }
        return null;
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(accessModeType);
    }

    @Override
    public String toString() {
        return this.accessStringType;
    }

    @Override
    public boolean equals(Object obj) {
        if ((obj == null)||(!obj.getClass().equals(this.getClass()))) return false;
        AccessModeTypes currentType = ((AccessModeTypes) obj);
        return currentType.getAccessModeType() == this.getAccessModeType();
    }

    public type getAccessModeType() {
        return accessModeType;
    }

    /**
     * Support method that checks if the given String is valid access mode
     * @param accessMode String with the access mode: READONLY,READWRITE,WRITEONLY,DYNAMIC or NOACESS
     */
    public static boolean isValidAccessMode(String accessMode) {
        return typeOf(accessMode) != null;
    }
}