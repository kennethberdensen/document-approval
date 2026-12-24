package com.example.docapproval.domain;

/** The text that identifies which copy a PDF is, and the watermark it carries. */
public final class CopyLabel {
    private CopyLabel() {}

    public static String official(int copyNo) {
        return copyNo <= 1 ? "ORIGINAL" : "REPRINT #" + (copyNo - 1);
    }

    /** Watermark for an unofficial preview, which is never counted. */
    public static String previewWatermark(Status status) {
        return status.isPrintable() ? "PREVIEW ONLY" : "DRAFT";
    }

    /** The original has no watermark; reprints are stamped with their number. */
    public static String officialWatermark(int copyNo) {
        return copyNo <= 1 ? null : official(copyNo);
    }
}
