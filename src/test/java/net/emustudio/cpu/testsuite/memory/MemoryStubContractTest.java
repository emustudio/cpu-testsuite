/* SPDX-FileCopyrightText: 2017-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.cpu.testsuite.memory;

import net.emustudio.emulib.number.Numbers.Strategy;
import net.emustudio.emulib.plugin.memory.MemoryListener;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

public abstract class MemoryStubContractTest<T extends Number> {
    protected MemoryStub<T> memory;

    protected abstract MemoryStub<T> createMemory(int strategy);

    protected abstract T[] cells(int... values);

    @Before
    public void setUpMemory() {
        memory = createMemory(Strategy.LITTLE_ENDIAN);
    }

    @Test
    public void initialMemoryIsZeroFilled() {
        assertEquals(1000, memory.getSize());
        for (T value : memory.read(0, memory.getSize())) {
            assertEquals(0, value.intValue());
        }
    }

    @Test
    public void singleCellWritesSupportOffsetsAndOverwrites() {
        for (int address : new int[] {0, 100, 500, 999}) {
            memory.write(address, cells(0x42)[0]);
            assertEquals(0x42, memory.read(address).intValue());
            memory.write(address, cells(0x43)[0]);
            assertEquals(0x43, memory.read(address).intValue());
            assertEquals(0x43, memory.peek(address).intValue());
        }
    }

    @Test
    public void arrayWritesStartAtTheAddress() {
        memory.write(10, cells(0x11, 0x22, 0x33));
        assertArrayEquals(cells(0, 0x11, 0x22, 0x33, 0), memory.read(9, 5));
    }

    @Test
    public void writesPreserveSignedCells() {
        memory.write(0, cells(-1)[0]);
        assertEquals(-1, memory.read(0).intValue());
        memory.write(1, cells(-1, 1));
        assertArrayEquals(cells(-1, -1, 1), memory.read(0, 3));
    }

    @Test
    public void readsReturnIndependentArrays() {
        memory.write(998, cells(0x11, 0x22));
        T[] result = memory.read(998, 2);
        assertArrayEquals(cells(0x11, 0x22), result);
        result[0] = cells(0)[0];
        assertEquals(0x11, memory.read(998).intValue());
        assertEquals(0, memory.read(1000, 0).length);
    }

    @Test
    public void rangesPastTheEndFailWithoutWriting() {
        assertThrows(IndexOutOfBoundsException.class, () -> memory.read(999, 2));
        assertThrows(IndexOutOfBoundsException.class, () -> memory.write(999, cells(1, 2)));
        assertEquals(0, memory.read(999).intValue());
    }

    @Test
    public void clearRestoresEveryCellToZero() {
        memory.write(0, cells(1)[0]);
        memory.write(999, cells(-1)[0]);
        memory.clear();
        for (T value : memory.read(0, memory.getSize())) {
            assertEquals(0, value.intValue());
        }
    }

    @Test
    public void writesNotifyListenersAboutChangedCells() {
        List<String> changes = new ArrayList<>();
        MemoryListener listener = (from, to) -> changes.add(from + ".." + to);
        memory.addMemoryListener(listener);

        memory.write(5, cells(1)[0]);
        memory.write(10, cells(1, 2, 3));
        memory.write(20, cells());
        memory.removeMemoryListener(listener);
        memory.write(6, cells(1)[0]);

        assertEquals(List.of("5..5", "10..12"), changes);
    }

    @Test
    public void replacingOrClearingMemoryNotifiesListenersAboutAllCells() {
        List<String> changes = new ArrayList<>();
        memory.addMemoryListener((from, to) -> changes.add(from + ".." + to));

        memory.setMemory(new short[4]);
        memory.clear();
        memory.setMemory(new short[0]);

        assertEquals(List.of("0..3", "0..3"), changes);
    }

    @Test
    public void suppliedWordStrategyIsPreserved() {
        assertEquals(Strategy.LITTLE_ENDIAN, memory.getWordReadingStrategy());
        int strategy = Strategy.BIG_ENDIAN | Strategy.REVERSE_BITS;
        assertEquals(strategy, createMemory(strategy).getWordReadingStrategy());
    }

    @Test(expected = IndexOutOfBoundsException.class)
    public void writingPastTheEndFails() {
        memory.write(1000, cells(1)[0]);
    }

    @Test(expected = IndexOutOfBoundsException.class)
    public void negativeReadsFail() {
        memory.read(-1);
    }
}
