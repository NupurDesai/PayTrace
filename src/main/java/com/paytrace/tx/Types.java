package com.paytrace.tx;

public final class Types {
    public enum Method { UPI, CARD, NET_BANKING, WALLET }
    public enum SourceStatus { SUCCESS, FAILED, PENDING }
    public enum Source { BANK, GATEWAY, MERCHANT }
    public enum Status { SUCCESS, FAILED, PENDING, INCONSISTENT }
    public enum ReconciliationStatus { NOT_RUN, MATCHED, MISMATCHED, MANUAL_REVIEW, AUTO_RESOLVED }
}
