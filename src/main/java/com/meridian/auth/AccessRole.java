package com.meridian.auth;

public enum AccessRole {
    OPERATOR(true, true, false, false),
    DISPATCHER(true, true, true, false),
    TENANT_ADMIN(true, true, true, false),
    SYSTEM_RECONCILER(false, false, true, true);

    private final boolean allocateStock;
    private final boolean readDocuments;
    private final boolean exportArchives;
    private final boolean searchAllTenants;

    AccessRole(
            boolean allocateStock,
            boolean readDocuments,
            boolean exportArchives,
            boolean searchAllTenants) {
        this.allocateStock = allocateStock;
        this.readDocuments = readDocuments;
        this.exportArchives = exportArchives;
        this.searchAllTenants = searchAllTenants;
    }

    public boolean canAllocateStock() {
        return allocateStock;
    }

    public boolean canReadDocuments() {
        return readDocuments;
    }

    public boolean canExportArchives() {
        return exportArchives;
    }

    public boolean canSearchAllTenants() {
        return searchAllTenants;
    }
}
