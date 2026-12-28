/* SPDX-FileCopyrightText: 2017-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.cpu.testsuite.memory;

import net.emustudio.emulib.plugin.memory.AbstractMemoryContext;

import java.util.Arrays;
import java.util.Objects;

abstract class AbstractMemoryStub<T extends Number> extends AbstractMemoryContext<T> implements MemoryStub<T> {
    private final int wordReadingStrategy;
    private final T zero;

    /** Backing cells exposed to concrete memory stubs. */
    protected T[] memory;

    protected AbstractMemoryStub(int wordReadingStrategy, T[] memory, T zero) {
        this.wordReadingStrategy = wordReadingStrategy;
        this.memory = Objects.requireNonNull(memory);
        this.zero = Objects.requireNonNull(zero);
        Arrays.fill(memory, zero);
    }

    /**
     * Replaces the backing cells without copying them, and notifies listeners about all new cells.
     *
     * @param memory new backing cells
     */
    protected final void setMemoryCells(T[] memory) {
        this.memory = Objects.requireNonNull(memory);
        notifyAllCellsChanged();
    }

    @Override
    public T read(int address) {
        return memory[address];
    }

    @Override
    public T[] read(int address, int count) {
        Objects.checkFromIndexSize(address, count, memory.length);
        return Arrays.copyOfRange(memory, address, address + count);
    }

    @Override
    public T peek(int address) {
        return memory[address];
    }

    @Override
    public void write(int address, T value) {
        memory[address] = value;
        notifyMemoryChanged(address, address);
    }

    @Override
    public void write(int address, T[] values) {
        Objects.checkFromIndexSize(address, values.length, memory.length);
        System.arraycopy(values, 0, memory, address, values.length);
        if (values.length > 0) {
            notifyMemoryChanged(address, address + values.length - 1);
        }
    }

    @Override
    public void clear() {
        Arrays.fill(memory, zero);
        notifyAllCellsChanged();
    }

    @Override
    public int getSize() {
        return memory.length;
    }

    @Override
    public int getWordReadingStrategy() {
        return wordReadingStrategy;
    }

    private void notifyAllCellsChanged() {
        if (memory.length > 0) {
            notifyMemoryChanged(0, memory.length - 1);
        }
    }
}
