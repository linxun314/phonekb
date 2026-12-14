package com.phonekb;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Public versions use vX.Y.Z or vX.Y.Z-beta.N. Stable sorts after beta of the same version. */
final class ReleaseVersion implements Comparable<ReleaseVersion> {
    private static final Pattern FORMAT = Pattern.compile(
            "v?([0-9]{1,6})[.]([0-9]{1,6})[.]([0-9]{1,6})(?:-beta[.]([0-9]{1,6}))?");
    final String tag;
    final boolean beta;
    private final int[] parts = new int[4];

    static ReleaseVersion parse(String tag) {
        if (tag == null) return null;
        Matcher m = FORMAT.matcher(tag);
        return m.matches() ? new ReleaseVersion(tag, m) : null;
    }

    private ReleaseVersion(String tag, Matcher m) {
        this.tag = tag;
        beta = m.group(4) != null;
        for (int i = 0; i < parts.length; i++) {
            String part = m.group(i + 1);
            parts[i] = part == null ? Integer.MAX_VALUE : Integer.parseInt(part);
        }
    }

    @Override public int compareTo(ReleaseVersion other) {
        for (int i = 0; i < parts.length; i++) {
            int diff = Integer.compare(parts[i], other.parts[i]);
            if (diff != 0) return diff;
        }
        return 0;
    }

    boolean eligible(boolean includeBeta, boolean prerelease, boolean draft) {
        return !draft && beta == prerelease && (!beta || includeBeta);
    }
}
