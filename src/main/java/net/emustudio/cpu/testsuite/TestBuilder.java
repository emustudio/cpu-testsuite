/* SPDX-FileCopyrightText: 2017-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.cpu.testsuite;

import net.emustudio.cpu.testsuite.injectors.MemoryAddress;
import net.emustudio.cpu.testsuite.injectors.MemoryByte;
import net.emustudio.cpu.testsuite.injectors.MemoryWord;
import net.emustudio.cpu.testsuite.injectors.NoOperInstr;
import net.emustudio.cpu.testsuite.injectors.OneOperInstr;
import net.emustudio.cpu.testsuite.injectors.TwoOperInstr;
import net.emustudio.cpu.testsuite.internal.Utils;
import net.emustudio.cpu.testsuite.verifiers.FlagsVerifier;
import net.emustudio.cpu.testsuite.verifiers.MemoryVerifier;

import javax.annotation.concurrent.NotThreadSafe;
import java.util.Objects;
import java.util.Random;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Abstract base class for building and configuring CPU instruction tests.
 * <p>
 * TestBuilder provides a fluent API for setting up test scenarios including:
 * <ul>
 *   <li>Configuring operands and their sources (memory, registers, immediate values)</li>
 *   <li>Setting up pre-conditions (flags, register values, memory contents)</li>
 *   <li>Executing instructions with various operand combinations</li>
 *   <li>Verifying post-conditions (flags, memory, register values)</li>
 * </ul>
 * <p>
 * The class uses method chaining to allow readable test construction. Concrete implementations
 * should extend this class and provide CPU-specific instruction execution methods.
 * <p>
 * <b>Usage example:</b>
 * <pre>{@code
 * Function<RunnerContext<Byte>, Integer> expected =
 *     context -> Byte.toUnsignedInt(context.first) + Byte.toUnsignedInt(context.second);
 * Generator.forSome8bitBinary(testBuilder
 *     .firstIsMemoryByteAt(0x1000)
 *     .secondIsMemoryByteAt(0x1001)
 *     .verifyByte(0x1000, expected)
 *     .run(0x80)); // CPU-specific opcode
 * }</pre>
 *
 * @param <TOperand> the type of operands (Byte or Integer)
 * @param <TTestBuilder> the concrete builder type for method chaining
 * @param <TCpuRunner> the CPU runner type
 * @param <TCpuVerifier> the CPU verifier type
 */
@SuppressWarnings("unused")
@NotThreadSafe
public abstract class TestBuilder<TOperand extends Number,
        TTestBuilder extends TestBuilder<TOperand, TTestBuilder, TCpuRunner, TCpuVerifier>,
        TCpuRunner extends CpuRunner<?>, TCpuVerifier extends CpuVerifier> {
    /**
     * The CPU runner used for manipulating CPU state during test execution.
     */
    protected final TCpuRunner cpuRunner;
    /**
     * The CPU verifier used for checking CPU state after test execution.
     */
    protected final TCpuVerifier cpuVerifier;
    /**
     * The test runner responsible for executing tests with injectors and verifiers.
     */
    protected final TestRunner<TCpuRunner, TOperand> runner;

    /**
     * Creates a new test builder with the specified CPU runner and verifier.
     *
     * @param cpuRunner the CPU runner for manipulating CPU state
     * @param cpuVerifier the CPU verifier for checking results
     */
    protected TestBuilder(TCpuRunner cpuRunner, TCpuVerifier cpuVerifier) {
        this.cpuRunner = Objects.requireNonNull(cpuRunner);
        this.cpuVerifier = Objects.requireNonNull(cpuVerifier);
        this.runner = new TestRunner<>(cpuRunner);
    }

    @SuppressWarnings("unchecked")
    private TTestBuilder self() {
        return (TTestBuilder) this;
    }

    /**
     * Clears all verifiers from the test runner.
     *
     * @return this test builder instance for method chaining
     */
    public TTestBuilder clearAllVerifiers() {
        runner.clearAllVerifiers();
        return self();
    }

    /**
     * Adds custom verifiers to be executed after the test runs.
     *
     * @param verifiers the verifier consumers to execute after test completion
     * @return this test builder instance for method chaining
     */
    @SuppressWarnings("unchecked")
    public TTestBuilder verifyAll(Consumer<RunnerContext<TOperand>>... verifiers) {
        runner.verifyAfterTest(verifiers);
        return self();
    }

    /**
     * Sets the specified register to a random value between 0 and maxValue (inclusive).
     *
     * @param register the register index to set
     * @param maxValue the maximum random value (inclusive)
     * @return this test builder instance for method chaining
     */
    public TTestBuilder registerIsRandom(int register, int maxValue) {
        Random random = new Random();
        runner.injectFirst((tmpRunner, argument) -> tmpRunner.setRegister(register, random.nextInt(maxValue + 1)));
        return self();
    }

    /**
     * Prints the value of the specified register during test execution.
     *
     * @param register the register index to print
     * @return this test builder instance for method chaining
     */
    public TTestBuilder printRegister(int register) {
        runner.injectTwoOperands((runner, first, second) ->
                System.out.printf("REG_%d=%x%n", register, runner.getRegisters().get(register))
        );
        return self();
    }

    /**
     * Prints the first and second operand values during test execution.
     *
     * @return this test builder instance for method chaining
     */
    public TTestBuilder printOperands() {
        runner.injectTwoOperands((runner, first, second) ->
                System.out.printf("first=%x, second=%x%n", first, second)
        );
        return self();
    }

    /**
     * Enables printing of the injecting process during test execution for debugging purposes.
     *
     * @return this test builder instance for method chaining
     */
    public TTestBuilder printInjectingProcess() {
        runner.printInjectingProcess();
        return self();
    }

    /**
     * Verifies CPU flags after executing the specified operation.
     *
     * @param flagsCheck the flags checker to verify expected flag states
     * @param operator the operation whose result flags should be verified
     * @return this test builder instance for method chaining
     */
    public TTestBuilder verifyFlags(FlagsCheck<TOperand, ?> flagsCheck, Function<RunnerContext<TOperand>, Integer> operator) {
        runner.verifyAfterTest(new FlagsVerifier<>(cpuVerifier, operator, flagsCheck));
        return self();
    }

    /**
     * Verifies that a byte at the specified memory address matches the result of the given operation.
     *
     * @param address the memory address to verify
     * @param operator the operation whose result should match the memory byte
     * @return this test builder instance for method chaining
     */
    public TTestBuilder verifyByte(int address, Function<RunnerContext<TOperand>, Integer> operator) {
        return verifyByte(context -> address, operator);
    }

    /**
     * Verifies that a word at the memory address computed by addressOperator matches the result of the given operation.
     *
     * @param addressOperator the function to compute the memory address
     * @param operator the operation whose result should match the memory word
     * @return this test builder instance for method chaining
     */
    public TTestBuilder verifyWord(Function<RunnerContext<TOperand>, Integer> addressOperator,
                                   Function<RunnerContext<TOperand>, Integer> operator) {
        runner.verifyAfterTest(new MemoryVerifier<>(cpuVerifier::checkMemoryTwoBytes, operator, addressOperator));
        return self();
    }

    /**
     * Verifies that a byte at the memory address computed by addressOperator matches the result of the given operation.
     *
     * @param addressOperator the function to compute the memory address
     * @param operator the operation whose result should match the memory byte
     * @return this test builder instance for method chaining
     */
    public TTestBuilder verifyByte(Function<RunnerContext<TOperand>, Integer> addressOperator,
                                   Function<RunnerContext<TOperand>, Integer> operator) {
        runner.verifyAfterTest(new MemoryVerifier<>(cpuVerifier::checkMemoryByte, operator, addressOperator));
        return self();
    }

    /**
     * Keeps the current injectors active after the test run completes.
     * Normally injectors are cleared after each test.
     *
     * @return this test builder instance for method chaining
     */
    public TTestBuilder keepCurrentInjectorsAfterRun() {
        runner.keepCurrentInjectorsAfterClear();
        return self();
    }

    /**
     * Keeps the current verifiers active and clears other verifiers after the test run completes.
     * Normally verifiers are cleared after each test.
     *
     * @return this test builder instance for method chaining
     */
    public TTestBuilder keepCurrentVerifiersAfterRun() {
        runner.keepCurrentVerifiersAfterClear();
        return self();
    }

    /**
     * Sets the first operand to the byte value stored at the specified memory address.
     *
     * @param address the memory address to read the byte from
     * @return this test builder instance for method chaining
     */
    public TTestBuilder firstIsMemoryByteAt(int address) {
        runner.injectFirst(new MemoryByte<>(address));
        return self();
    }

    /**
     * Sets the second operand to the byte value stored at the specified memory address.
     *
     * @param address the memory address to read the byte from
     * @return this test builder instance for method chaining
     */
    public TTestBuilder secondIsMemoryByteAt(int address) {
        runner.injectSecond(new MemoryByte<>(address));
        return self();
    }

    /**
     * Sets the first operand to the word (16-bit) value stored at the specified memory address.
     *
     * @param address the memory address to read the word from
     * @return this test builder instance for method chaining
     */
    public TTestBuilder firstIsMemoryWordAt(int address) {
        runner.injectFirst(new MemoryWord<>(address));
        return self();
    }

    /**
     * Sets the second operand to the word (16-bit) value stored at the specified memory address.
     *
     * @param address the memory address to read the word from
     * @return this test builder instance for method chaining
     */
    public TTestBuilder secondIsMemoryWordAt(int address) {
        runner.injectSecond(new MemoryWord<>(address));
        return self();
    }

    /**
     * Sets the first operand to a memory address specified as a byte value.
     *
     * @param value the memory address as a byte value
     * @return this test builder instance for method chaining
     */
    public TTestBuilder firstIsMemoryAddressByte(int value) {
        runner.injectFirst(new MemoryAddress<>((byte) value));
        return self();
    }

    /**
     * Sets the second operand to a memory address specified as a byte value.
     *
     * @param value the memory address as a byte value
     * @return this test builder instance for method chaining
     */
    public TTestBuilder secondIsMemoryAddressByte(int value) {
        runner.injectSecond(new MemoryAddress<>((byte) value));
        return self();
    }

    /**
     * Sets the first operand to a memory address specified as a word (16-bit) value.
     *
     * @param value the memory address as a word value
     * @return this test builder instance for method chaining
     */
    public TTestBuilder firstIsMemoryAddressWord(int value) {
        runner.injectFirst(new MemoryAddress<>(value));
        return self();
    }

    /**
     * Sets the second operand to a memory address specified as a word (16-bit) value.
     *
     * @param value the memory address as a word value
     * @return this test builder instance for method chaining
     */
    public TTestBuilder secondIsMemoryAddressWord(int value) {
        runner.injectSecond(new MemoryAddress<>(value));
        return self();
    }

    /**
     * Writes the second operand as a word value to the memory address specified by the first operand.
     *
     * @return this test builder instance for method chaining
     */
    public TTestBuilder firstIsAddressAndSecondIsMemoryWord() {
        runner.injectTwoOperands(this::writeWord);
        return self();
    }

    /**
     * Writes the first operand as a word value to the memory address specified by the second operand.
     *
     * @return this test builder instance for method chaining
     */
    public TTestBuilder secondIsAddressAndFirstIsMemoryWord() {
        runner.injectTwoOperands((tmpRunner, first, second) -> writeWord(tmpRunner, second, first));
        return self();
    }

    /**
     * Writes the second operand as a byte value to the memory address specified by the first operand.
     *
     * @return this test builder instance for method chaining
     */
    public TTestBuilder firstIsAddressAndSecondIsMemoryByte() {
        runner.injectTwoOperands(this::writeByte);
        return self();
    }

    /**
     * Writes the first operand as a byte value to the memory address specified by the second operand.
     *
     * @return this test builder instance for method chaining
     */
    public TTestBuilder secondIsAddressAndFirstIsMemoryByte() {
        runner.injectTwoOperands((tmpRunner, first, second) -> writeByte(tmpRunner, second, first));
        return self();
    }

    private void writeWord(TCpuRunner tmpRunner, TOperand address, TOperand value) {
        tmpRunner.setWord(ensureMemoryAt(tmpRunner, address), value.intValue());
    }

    private void writeByte(TCpuRunner tmpRunner, TOperand address, TOperand value) {
        tmpRunner.setByte(ensureMemoryAt(tmpRunner, address), value.intValue());
    }

    private int ensureMemoryAt(TCpuRunner tmpRunner, TOperand operand) {
        int address = Utils.toAddress(operand);
        tmpRunner.ensureProgramSize(address + 4);
        return address;
    }

    /**
     * Sets the CPU flags to the specified value before test execution.
     *
     * @param flags the flags value to set
     * @return this test builder instance for method chaining
     */
    public TTestBuilder setFlags(int flags) {
        runner.injectFirst((tmpRunner, argument) -> tmpRunner.setFlags(flags));
        return self();
    }

    /**
     * Expands the program memory to ensure it can accommodate the address computed by the given function.
     *
     * @param address the function to compute the required memory address
     * @return this test builder instance for method chaining
     */
    public TTestBuilder expandMemory(Function<Number, Integer> address) {
        runner.injectFirst((tmpRunner, argument) -> tmpRunner.ensureProgramSize(address.apply(argument)));
        return self();
    }

    /**
     * Executes an instruction with no operands.
     *
     * @param instruction the instruction bytes to execute
     * @return the test runner for this execution
     */
    public TestRunner<TCpuRunner, TOperand> run(int... instruction) {
        return prepareTest().injectNoOperand(new NoOperInstr<>(instruction));
    }

    /**
     * Executes an instruction with the first operand.
     *
     * @param instruction the instruction bytes to execute
     * @return the test runner for this execution
     */
    public TestRunner<TCpuRunner, TOperand> runWithFirstOperand(int... instruction) {
        return prepareTest().injectFirst(new OneOperInstr<>(instruction));
    }

    /**
     * Executes an instruction with the second operand.
     *
     * @param instruction the instruction bytes to execute
     * @return the test runner for this execution
     */
    public TestRunner<TCpuRunner, TOperand> runWithSecondOperand(int... instruction) {
        return prepareTest().injectSecond(new OneOperInstr<>(instruction));
    }

    /**
     * Executes an instruction with the first 8-bit operand, placing an additional opcode after the operand.
     *
     * @param opcodeAfterOperand the opcode byte to place after the operand
     * @param instruction the instruction bytes to execute
     * @return the test runner for this execution
     */
    public TestRunner<TCpuRunner, TOperand> runWithFirst8bitOperandWithOpcodeAfter(int opcodeAfterOperand, int... instruction) {
        return runWithFirstAsByte(
                new OneOperInstr<TCpuRunner, Byte>(instruction).placeOpcodesAfterOperand(opcodeAfterOperand)
        );
    }

    /**
     * Executes an instruction with the first operand as an 8-bit value.
     *
     * @param instruction the instruction bytes to execute
     * @return the test runner for this execution
     */
    public TestRunner<TCpuRunner, TOperand> runWithFirst8bitOperand(int... instruction) {
        return runWithFirstAsByte(new OneOperInstr<>(instruction));
    }

    /**
     * Executes an instruction with the first 8-bit operand used twice (for both operand positions).
     *
     * @param instruction the instruction bytes to execute
     * @return the test runner for this execution
     */
    public TestRunner<TCpuRunner, TOperand> runWithFirst8bitOperandTwoTimes(int... instruction) {
        TwoOperInstr<TCpuRunner, Byte> injector = new TwoOperInstr<>(instruction);
        return runWithFirstAsByte((tmpRunner, first) -> injector.inject(tmpRunner, first, first));
    }

    /**
     * Executes an instruction with both operands, placing an additional opcode after the operands.
     *
     * @param opcodeAfter the opcode byte to place after the operands
     * @param instruction the instruction bytes to execute
     * @return the test runner for this execution
     */
    public TestRunner<TCpuRunner, TOperand> runWithBothOperandsWithOpcodeAfter(int opcodeAfter, int... instruction) {
        return prepareTest().injectTwoOperands(
                new TwoOperInstr<TCpuRunner, TOperand>(instruction).placeOpcodesAfterOperands(opcodeAfter)
        );
    }

    private TestRunner<TCpuRunner, TOperand> runWithFirstAsByte(BiConsumer<TCpuRunner, Byte> injector) {
        return prepareTest().injectFirst((tmpRunner, first) -> injector.accept(tmpRunner, first.byteValue()));
    }

    private TestRunner<TCpuRunner, TOperand> prepareTest() {
        TestRunner<TCpuRunner, TOperand> tmpRunner = runner.clone();

        runner.clearInjectors();
        runner.clearVerifiers();
        return tmpRunner;
    }
}
