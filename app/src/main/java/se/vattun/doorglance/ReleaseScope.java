package se.vattun.doorglance;

/** This public release supports a direct local Protect connection only. */
final class ReleaseScope {
    static final boolean EXTERNAL_ACCESS = false;
    static final String EXTERNAL_NOTICE = "External access (mobile data / away from home) will be added in a future release.";
    static void requireExternalAccess() {
        if (!EXTERNAL_ACCESS) throw new IllegalStateException(EXTERNAL_NOTICE);
    }
}
