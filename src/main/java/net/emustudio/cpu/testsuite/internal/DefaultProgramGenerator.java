/* SPDX-FileCopyrightText: 2017-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.cpu.testsuite.internal;

import net.emustudio.cpu.testsuite.CpuRunner;

import javax.annotation.concurrent.NotThreadSafe;
import java.util.ArrayList;
import java.util.List;

/**
 * Default program generator for creating instruction byte sequences.
 * <p>
 * This class assembles a complete program from opcodes, operands, and optional opcodes-after-operands.
 * It handles both Byte and Integer operand types, converting them appropriately to the instruction stream.
 *
 * @param <TOperand> the type of operands (Byte or Integer)
 */
@NotThreadSafe
public class DefaultProgramGenerator<TOperand extends Number> {
    private final List<Short> opcodes = new ArrayList<>();
    private final List<Short> opcodesAfterOperand = new ArrayList<>();

    /**
     * Creates a new program generator.
     */
    public DefaultProgramGenerator() {
    }

    /**
     * Adds opcodes to the instruction.
     *
     * @param opcodes the opcode bytes to add
     */
    public void addOpcodes(int... opcodes) {
        append(this.opcodes, opcodes);
    }

    /**
     * Adds opcodes to be placed after the operands.
     *
     * @param opcodes the opcode bytes to add after operands
     */
    public void addOpcodesAfterOperands(int... opcodes) {
        append(this.opcodesAfterOperand, opcodes);
    }

    private static void append(List<Short> target, int... opcodes) {
        for (int opcode : opcodes) {
            target.add((short) opcode);
        }
    }

    /**
     * Generates the program, loads it into the CPU runner and makes sure every operand can be used as an address
     * of a two-byte value.
     *
     * @param cpuRunner the CPU runner instance
     * @param operands the operand values (Byte or Integer) for this program
     * @throws IllegalStateException if operand type is not Byte or Integer
     */
    @SafeVarargs
    public final void inject(CpuRunner<?> cpuRunner, TOperand... operands) {
        cpuRunner.setProgram(generate(cpuRunner.getWordReadingStrategy(), operands));
        for (TOperand operand : operands) {
            cpuRunner.ensureProgramSize(requiredMemorySize(operand));
        }
    }

    /**
     * Generates the complete program by combining opcodes, operands, and opcodes-after-operands.
     *
     * @param wordReadingStrategy memory stub strategy for encoding Integer operands
     * @param operands the operand values (Byte or Integer) for this program
     * @return a list of Short values representing the generated program
     * @throws IllegalStateException if operand type is not Byte or Integer
     */
    @SafeVarargs
    public final List<Short> generate(int wordReadingStrategy, TOperand... operands) {
        List<Short> program = new ArrayList<>(opcodes);
        for (TOperand operand : operands) {
            if (operand instanceof Byte) {
                program.add((short)(operand.byteValue() & 0xFF));
            } else if (operand instanceof Integer) {
                for (short value : WordLayout.encode(operand.intValue(), wordReadingStrategy)) {
                    program.add(value);
                }
            } else {
                throw new IllegalStateException("Operand type can be either Byte or Integer");
            }
        }
        program.addAll(opcodesAfterOperand);

        return program;
    }

    // Covers both bytes of a word at the operand's address; Integer addresses use their low 16 bits.
    private static int requiredMemorySize(Number operand) {
        return (Utils.toAddress(operand) & 0xFFFF) + 2;
    }

    /**
     * Returns a string representation of the configured opcodes before and after operands.
     *
     * @return a string representation of the instruction
     */
    @Override
    public String toString() {
        return String.format("instruction: %s%s",
            Utils.toHexString(opcodes.toArray()),
            Utils.toHexString(opcodesAfterOperand.toArray()));
    }
}
