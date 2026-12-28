/* SPDX-FileCopyrightText: 2017-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.cpu.testsuite.memory;

import net.emustudio.emulib.plugin.memory.MemoryContext;

/**
 * Mutable in-memory {@link MemoryContext} used by CPU tests.
 * <p>
 * Besides the context, which the CPU uses, a stub lets tests replace, clear and measure the memory.
 *
 * @param <T> memory cell type
 */
@SuppressWarnings("unused")
public interface MemoryStub<T extends Number> extends MemoryContext<T> {
    /**
     * Replaces the complete memory contents. The memory size becomes the length of the array.
     *
     * @param memory new cells represented as unsigned byte values in shorts
     */
    void setMemory(short[] memory);

    /**
     * Returns the number of cells.
     *
     * @return memory size
     */
    int getSize();

    /**
     * Sets every cell to zero. The size does not change.
     */
    void clear();

    /**
     * Returns the emuLib word-reading strategy configured for this memory.
     *
     * @return configured word-reading strategy, a combination of {@link net.emustudio.emulib.number.Numbers.Strategy}
     * flags
     */
    int getWordReadingStrategy();
}
