package de.gambling.core.attack;

import de.gambling.core.Ranks;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class QuestRankTest {

    @Test
    void dailyQuestsDeterministicAndDistinct() {
        UUID id = UUID.randomUUID();
        List<Quests.Quest> a = Quests.questsFor(id, 20000), b = Quests.questsFor(id, 20000);
        assertEquals(a, b, "gleicher Tag = gleiche Quests");
        assertEquals(3, a.size());
        var types = new HashSet<Quests.Type>();
        for (var q : a) assertTrue(types.add(q.type()), "keine doppelten Quest-Arten");
        boolean differs = false;
        for (int d = 1; d < 10; d++) if (!Quests.questsFor(id, 20000 + d).equals(a)) differs = true;
        assertTrue(differs, "Quests wechseln über die Tage");
    }

    @Test
    void ranks() {
        assertEquals("Neuling", Ranks.forBalance(0).name());
        assertEquals("Spieler", Ranks.forBalance(2_500).name());
        assertEquals("High Roller", Ranks.forBalance(99_999).name());
        assertEquals("Casino-Legende", Ranks.forBalance(5_000_000).name());
        assertEquals("Zocker", Ranks.next(5_000).name());
        assertNull(Ranks.next(2_000_000));
    }
}
