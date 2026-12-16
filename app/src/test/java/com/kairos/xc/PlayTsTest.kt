package com.kairos.xc

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 4.0.2 «TS come Wolf»: quando la diretta si apre in VLC (FFmpeg) invece che in ExoPlayer */
class PlayTsTest {
    @Test fun regola() {
        assertTrue("automatico + TS", Play.liveByTsRule("auto", "ts", "B"))
        assertTrue("automatico + formato automatico (parte dal TS)", Play.liveByTsRule("auto", "auto", "C"))
        assertFalse("HLS: resta ExoPlayer", Play.liveByTsRule("auto", "hls", "B"))
        assertFalse("chiavetta da 1 GB: resta ExoPlayer", Play.liveByTsRule("auto", "ts", "D"))
        assertFalse("scelto ExoPlayer dal pannello", Play.liveByTsRule("exo", "ts", "B"))
        assertFalse("scelto VLC dal pannello: vale la scelta, non la regola", Play.liveByTsRule("vlc", "ts", "B"))
    }
}
