package com.hilthongames.towerdefense.client.graphics;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.hilthongames.towerdefense.rules.EnemyType;
import java.util.stream.IntStream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class TrackTest {
    /** Enemies take turns between two ways in, so each way gets only the even or only the odd numbers. */
    @ParameterizedTest
    @EnumSource(mode = EnumSource.Mode.EXCLUDE, names = "JUGGERNAUT")
    void enemiesSpreadOutOnEveryWayIn(EnemyType type) {
        for (int ways = 1; ways <= 2; ways++) {
            int step = ways;
            for (int way = 0; way < ways; way++) {
                long places = IntStream.iterate(way, number -> number + step).limit(12)
                        .mapToDouble(number -> Track.offset(type, number)).distinct().count();
                assertTrue(places > 1, type + " walks in single file on way " + way + " of " + ways);
            }
        }
    }
}
