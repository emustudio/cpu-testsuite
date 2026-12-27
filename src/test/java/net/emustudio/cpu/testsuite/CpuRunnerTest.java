/* SPDX-FileCopyrightText: 2017-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.cpu.testsuite;

import net.emustudio.cpu.testsuite.memory.ByteMemoryStub;
import net.emustudio.cpu.testsuite.support.SimpleCpuRunner;
import net.emustudio.emulib.application.ApplicationApi;
import net.emustudio.emulib.application.PluginSettings;
import net.emustudio.emulib.application.annotations.Annotations;
import net.emustudio.emulib.number.Numbers;
import net.emustudio.emulib.plugin.PluginDescriptor;
import net.emustudio.emulib.plugin.cpu.AbstractCPU;
import net.emustudio.emulib.plugin.cpu.CPU;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class CpuRunnerTest {
    @Test
    public void resetStartsTheCpuAtAddressZero() {
        CPU cpu = mock(CPU.class);
        SimpleCpuRunner runner = new SimpleCpuRunner(cpu, new ByteMemoryStub(Numbers.Strategy.LITTLE_ENDIAN));

        runner.reset();

        verify(cpu).reset(0);
    }

    @Test
    public void stepChecksReturnedTerminalState() {
        CPU cpu = mock(CPU.class);
        when(cpu.step()).thenReturn(CPU.RunState.STATE_STOPPED_NORMAL);
        SimpleCpuRunner runner = new SimpleCpuRunner(cpu, new ByteMemoryStub(Numbers.Strategy.LITTLE_ENDIAN));
        runner.expectRunState(CPU.RunState.STATE_STOPPED_NORMAL);

        runner.step();
    }

    @Test
    public void stepRejectsUnexpectedReturnedState() {
        CPU cpu = mock(CPU.class);
        when(cpu.step()).thenReturn(CPU.RunState.STATE_STOPPED_BAD_INSTR);
        SimpleCpuRunner runner = new SimpleCpuRunner(cpu, new ByteMemoryStub(Numbers.Strategy.LITTLE_ENDIAN));

        AssertionError failure = assertThrows(AssertionError.class, runner::step);

        assertTrue(failure.getMessage().contains("PC=0"));
        assertTrue(failure.getMessage().contains("instruction fallout"));
    }

    @Test
    public void stepPreservesExecutionFailureAsAssertionCause() {
        CPU cpu = mock(CPU.class);
        RuntimeException executionFailure = new IllegalStateException("Invalid instruction");
        when(cpu.step()).thenThrow(executionFailure);
        SimpleCpuRunner runner = new SimpleCpuRunner(cpu, new ByteMemoryStub(Numbers.Strategy.LITTLE_ENDIAN));

        AssertionError failure = assertThrows(AssertionError.class, runner::step);

        assertSame(executionFailure, failure.getCause());
    }

    @Test
    public void testEnsureProgramSizeUsesCpuAddressSpaceSize() {
        CPU cpu = mock(CPU.class);
        when(cpu.getAddressSpaceSize()).thenReturn(256);
        ByteMemoryStub memory = new ByteMemoryStub(Numbers.Strategy.LITTLE_ENDIAN);
        SimpleCpuRunner runner = new SimpleCpuRunner(cpu, memory);

        runner.ensureProgramSize(1);

        assertEquals(256, memory.getSize());
    }

    @Test
    public void runnerStepsAbstractCpuAfterReset() {
        ByteMemoryStub memory = new ByteMemoryStub(Numbers.Strategy.LITTLE_ENDIAN);
        SimpleCpuRunner runner = new SimpleCpuRunner(new TinyCpu(memory), memory);
        runner.setProgram(TinyCpu.NOP, TinyCpu.HALT);
        runner.reset();

        runner.step();
        runner.expectRunState(CPU.RunState.STATE_STOPPED_NORMAL);
        runner.step();
    }

    @Test
    public void failingInstructionsOfAbstractCpuAreExpectedAsRunStates() {
        ByteMemoryStub memory = new ByteMemoryStub(Numbers.Strategy.LITTLE_ENDIAN);
        SimpleCpuRunner runner = new SimpleCpuRunner(new TinyCpu(memory), memory);

        runner.setProgram(0xFF, TinyCpu.NOP);
        runner.reset();
        runner.expectRunState(CPU.RunState.STATE_STOPPED_BAD_INSTR);
        runner.step();

        runner.setProgram(TinyCpu.NOP, TinyCpu.NOP);
        runner.reset();
        runner.expectRunState(CPU.RunState.STATE_STOPPED_BREAK);
        runner.step();
        runner.step();
        runner.expectRunState(CPU.RunState.STATE_STOPPED_ADDR_FALLOUT);
        runner.step();
    }

    private static final class TinyCpu extends AbstractCPU {
        static final int NOP = 0x00;
        static final int HALT = 0x76;

        private final ByteMemoryStub memory;
        private int pc;

        TinyCpu(ByteMemoryStub memory) {
            super(0, applicationApi(), mock(PluginSettings.class));
            this.memory = memory;
        }

        private static ApplicationApi applicationApi() {
            ApplicationApi applicationApi = mock(ApplicationApi.class);
            when(applicationApi.getAnnotations()).thenReturn(mock(Annotations.class));
            return applicationApi;
        }

        @Override
        public PluginDescriptor getDescriptor() {
            return PluginDescriptor.parse("type: cpu\npluginClass: " + TinyCpu.class.getName()
                    + "\ntitle: Tiny CPU\nversion: 1.0.0\n", "test");
        }

        @Override
        protected RunState stepInternal() {
            int opcode = memory.read(pc++);
            if (opcode == HALT) {
                return RunState.STATE_STOPPED_NORMAL;
            }
            if (opcode != NOP) {
                throw new IllegalStateException("Unknown instruction " + opcode);
            }
            return RunState.STATE_RUNNING;
        }

        @Override
        protected void resetInternal(int address) {
            pc = address;
        }

        @Override
        protected int getInstructionLocation() {
            return pc;
        }

        @Override
        protected void setInstructionLocationInternal(int address) {
            pc = address;
        }

        @Override
        public int getAddressSpaceSize() {
            return 2;
        }

        @Override
        public boolean isAutomationSupported() {
            return false;
        }

        @Override
        public void initialize() {
        }

        @Override
        public void destroy() {
        }
    }
}
