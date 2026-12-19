package dev.ivlyrics.spotify;

/** Version-specific bindings for Spotify's obfuscated UI. Never guess on an unknown build. */
enum SpotifyHostProfile {
    V9_1_42("9.1.42.2058", 0,
            new Card("p.zt01", "b", 8, "p.pf30", "a", "a", "p.ea30", "i", "p.q930",
                    "p.uba0", "p.kca0", "p.skr", null),
            new Compose("p.gge", "p.heu", "androidx.compose.ui.Modifier", "p.f34", "b", "p.xx4"),
            null, null),
    V9_1_80("9.1.80.2221", 0,
            new Card("p.g5a0", "a", 8, "p.yca0", "d", null, "p.f5a0", "j", "p.s4a0",
                    "p.iui0", "p.dvi0", "p.mdw", "p.mk61"),
            new Compose("p.ryz", "kotlin.jvm.functions.Function1", "p.wmg0", "p.jy81", "b", "p.p16"),
            new Order("p.ivi0", "p.gx21"),
            new Inline("p.nba0", "c1", 0, int.class, "p.lba0", "p.x181", "p.cp5", 2, "d", "e",
                    "p.tmg0", "p.bo01", "p.tld1", "y", false)),
    V9_2_4("9.2.4.2659", 148916405,
            new Card("p.kdt1", "a", 9, "p.pth0", "d", null, "p.nkh0", "k", "p.akh0",
                    "p.kkr0", "p.clr0", "p.kt10", "p.pnj1"),
            new Compose("p.lvk", "p.bn50", "p.tzo0", "p.os5", "a", "p.ce7"),
            new Order("p.jlr0", "p.pef1"),
            new Inline("p.vch0", "a1", 2, byte.class, "p.urh0", "p.vel1", "p.ww6", 3, "d", "e",
                    "p.qzo0", "p.htc1", "p.j6s1", "C", true)),
    V9_2_6("9.2.6.2785", 149179431,
            new Card("p.o1u1", "b", 9, "p.e5i0", "d", null, "p.rvh0", "k", "p.evh0",
                    "p.tyr0", "p.lzr0", "p.m520", "p.nak1"),
            new Compose("p.a1l", "p.xy50", "p.ldp0", "p.ft5", "b", "p.jf7"),
            new Order("p.szr0", "p.ezf1"),
            new Inline("p.rxh0", "a1", 1, byte.class, "p.e3i0", "p.j2m1", "p.cy6", 3, "d", "e",
                    "p.idp0", "p.ded1", "p.dus1", "T", true)),
    V9_2_8("9.2.8.2987", 149442989,
            new Card("p.ssv1", "h", 9, "p.h3j0", "d", null, "p.eti0", "k", "p.rsi0",
                    "p.l1t0", "p.d2t0", "p.nl20", "p.hsl1"),
            new Compose("p.acl", "p.ci60", "p.yfq0", "p.vv5", "a", "p.ui7"),
            new Order("p.j2t0", "p.dah1"),
            new Inline("p.hrg0", "b1", 11, byte.class, "p.z0j0", "p.dkn1", "p.c1x", 2, null, "d",
                    "p.vfq0", "p.koe1", "p.xfu1", "s", true)),
    V9_2_12("9.2.12.3767", 149972737,
            new Card("p.mjx1", "f", 9, "p.f4k0", "d", null, "p.buj0", "k", "p.otj0",
                    "p.q6u0", "p.j7u0", "p.od30", "p.o8n1"),
            new Compose("p.oul", "p.db70", "p.xkr0", "p.sz5", "a", "p.rn7"),
            new Order("p.q7u0", "p.joi1"),
            new Inline("p.ohg0", "e", 24, byte.class, "p.a2k0", "p.r3p1", null, 0, null, null,
                    "p.ukr0", "p.j2g1", "p.e4w1", "z", true));

    final String versionName;
    final long versionCode;
    final Card card;
    final Compose compose;
    final Order order;
    final Inline inline;

    SpotifyHostProfile(String versionName, long versionCode, Card card, Compose compose, Order order, Inline inline) {
        this.versionName = versionName;
        this.versionCode = versionCode;
        this.card = card;
        this.compose = compose;
        this.order = order;
        this.inline = inline;
    }

    static SpotifyHostProfile forVersion(String versionName, long versionCode) {
        for (SpotifyHostProfile profile : values()) {
            if (profile.versionName.equals(versionName) && (profile.versionCode == 0 || profile.versionCode == versionCode)) {
                return profile;
            }
        }
        return null;
    }

    boolean supportsSingAlong() {
        return this == V9_1_80 || this == V9_2_4 || this == V9_2_6 || this == V9_2_8 || this == V9_2_12;
    }

    boolean usesNativeLyricsAvailability() {
        return this == V9_2_12;
    }

    static Class<?> type(ClassLoader loader, String name) throws ClassNotFoundException {
        return Class.forName(name, false, loader);
    }

    record Card(String rendererOwner, String rendererMethod, int composerIndex, String availabilityOwner,
                String availabilityMethod, String availabilityBranch, String seedOwner, String seedField,
                String model, String section, String sectionType, String readyEvent, String readyAuxiliary) {}

    record Compose(String composer, String function, String modifier, String androidViewOwner,
                   String androidViewMethod, String aspectRatio) {}

    record Order(String owner, String state) {}

    record Inline(String rendererOwner, String rendererMethod, int rendererBranch, Class<?> rendererBranchType,
                  String model, String unit, String visibilityOwner, int visibilityBranch,
                  String playbackField, String mixingField, String emptyModifier, String widthOwner, String paddingOwner, String paddingMethod,
                  boolean modifierFirst) {}
}
