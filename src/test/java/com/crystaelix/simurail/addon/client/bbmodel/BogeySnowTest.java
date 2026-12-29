package com.crystaelix.simurail.addon.client.bbmodel;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BogeySnowTest {
    @Test void oldAndExcluded() {
        for (String s : new String[]{"SideFrame", "侧架|挂雪=ff", "热源|挂雪=FF|积灰雪=ffff",
                "轮缘|积灰雪=FFFF", "Tread|积灰雪=FFFF", "轴箱|积灰雪=XXFF", "梁|挂雪=ff|积灰雪=FF00"}) {
            assertNull(BogeySnow.parse(s), s);
        }
        assertEquals(0f, BogeySnow.amount(null));
    }

    @Test void surfaceAndVerticalGain() {
        var weak = BogeySnow.parse("侧架|积灰雪=00ff");
        var strong = BogeySnow.parse("侧架|挂雪=FF|积灰雪=80Ff");
        var half = BogeySnow.parse("支架|挂雪=ff|积灰雪=ff80");
        assertEquals(0f, strong.coverage(-1, 1));
        assertEquals(1f, strong.coverage(1, 0));
        assertEquals(128f/255, half.coverage(1, 1));
        assertTrue(strong.coverage(0, 0) > weak.coverage(0, 1));
        assertTrue(strong.coverage(0, 1) > strong.coverage(0, 0));
        assertEquals(weak.coverage(1, 1), strong.coverage(1, 1));
    }
}
