# CPU Test Suite

[![CPU Test Suite Build](https://github.com/emustudio/cpu-testsuite/actions/workflows/build.yml/badge.svg)](https://github.com/emustudio/cpu-testsuite/actions/workflows/build.yml)
![Maven Central Version](https://img.shields.io/maven-central/v/net.emustudio/cpu-testsuite_12)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](https://www.gnu.org/licenses/gpl-3.0)

CPU Test Suite is a declarative test framework for emuStudio CPU plug-ins. A test describes how operands are injected, executes one CPU instruction, and verifies registers, flags, or memory across generated operand values.

The library provides the reusable execution engine. Each CPU plug-in supplies small adapters for its own registers and flags.

## Requirements

- Java 11 or later for consumers.
- An emuStudio CPU implementing the `CPU` contract of the emuLib version listed below. With emuLib 13 the CPU usually extends `AbstractCPU`.
- A linearly addressed `Byte` or `Short` memory context.
- Word injection, instruction operands, and verification share the memory stub's emuLib word-reading strategy.
- JUnit 4 in the consumer test runtime.

## Installation

The artifact suffix identifies the emuLib major version.

### Stable release

CPU Test Suite `1.2.1` uses emuLib `12.1.0`.

#### Gradle

```groovy
testImplementation 'net.emustudio:cpu-testsuite_12:1.2.1'
```

#### Maven

```xml
<dependency>
  <groupId>net.emustudio</groupId>
  <artifactId>cpu-testsuite_12</artifactId>
  <version>1.2.1</version>
  <scope>test</scope>
</dependency>
```

### Development snapshot

The development build requires emuLib `13.0.0-SNAPSHOT` and uses the coordinates
`net.emustudio:cpu-testsuite_13:2.0.0-SNAPSHOT`.
[Gradle and Maven setup](https://central.sonatype.org/publish/publish-portal-snapshots/#consuming-snapshot-releases-for-your-project)

It uses the emuLib 13 packages `net.emustudio.emulib.number` (`Numbers`), `net.emustudio.emulib.plugin.cpu` and
`net.emustudio.emulib.plugin.memory`. Version `2.0.0` follows the redesigned emuLib 13 API, so it is not compatible
with the earlier `1.3.0-SNAPSHOT`. Test definitions (builders, injectors, verifiers and flag checks) only change their
imports; see [Memory and address-space behavior](#memory-and-address-space-behavior) and [Debugging](#debugging) for
the changed memory stubs and run states.

emuLib leaves logging to the application, but its abstract classes log through SLF4J. Add `org.slf4j:slf4j-api`, and
optionally a provider, to the test runtime:

```groovy
testRuntimeOnly 'org.slf4j:slf4j-api:2.0.17'
```

## How a test runs

For every generated operand pair, `TestRunner` performs the same sequence:

1. Reset the CPU to address 0.
2. Restore flags retained from the previous case, if any.
3. Run all configured injectors.
4. Capture a `RunnerContext` containing operands and pre-execution CPU state.
5. Execute one CPU step.
6. Run all configured verifiers.

The main types are:

| Type | Responsibility |
| --- | --- |
| `Generator` | Produces exhaustive, random, or explicit operand values. |
| `TestBuilder` | Fluent base class that assembles injectors and verifiers. |
| `TestRunner` | Executes the reset → inject → step → verify lifecycle. |
| `CpuRunner` | CPU-specific adapter for execution, registers, flags, and memory. |
| `CpuVerifier` | CPU-specific assertion adapter. |
| `FlagsCheck` | Optional CPU-specific flag expectation builder. |
| `RunnerContext` | Immutable snapshot passed to verifiers. |

## Consumer setup

A CPU plug-in normally defines:

- a `CpuRunner` subclass implementing register, flag, PC, and SP access;
- a `CpuVerifier` subclass implementing flag assertions;
- optionally, a `FlagsCheck` subclass describing flag semantics;
- a concrete `TestBuilder` specialized for `Byte` or `Integer` operands.

`ByteTestBuilder`, `IntegerTestBuilder`, register helpers, and pair helpers are consumer conventions, not classes supplied by this library. They should extend the generic base directly, for example:

```java
final class ByteTestBuilder extends TestBuilder<
        Byte, ByteTestBuilder, MyCpuRunner, MyCpuVerifier> {

    ByteTestBuilder(MyCpuRunner runner, MyCpuVerifier verifier) {
        super(runner, verifier);
    }

    ByteTestBuilder firstIsRegister(int register) {
        runner.injectFirst((cpu, value) ->
                cpu.setRegister(register, Byte.toUnsignedInt(value)));
        return this;
    }
}
```

CPU-specific helpers can then make instruction tests concise:

```java
ByteTestBuilder test = new ByteTestBuilder(cpuRunner, cpuVerifier)
        .firstIsRegister(REG_A)
        .secondIsRegister(REG_B)       // consumer-defined helper
        .verifyRegister(               // consumer-defined helper
                REG_A,
                context -> Byte.toUnsignedInt(context.first)
                        + Byte.toUnsignedInt(context.second));

Generator.forSome8bitBinary(test.run(0x80));
```

The expectation lambda is test logic: an incorrect expression produces an incorrect expected result.
Each verifier takes its expected-result function explicitly. Reuse a local function when several checks describe the same result:

```java
Function<RunnerContext<Byte>, Integer> expected =
        context -> Byte.toUnsignedInt(context.first) + Byte.toUnsignedInt(context.second);
test.verifyByte(0x100, expected).verifyFlags(flagsCheck, expected);
```

## Built-in builder operations

`TestBuilder` supplies reusable operations for:

- injecting bytes or 16-bit words at fixed memory addresses;
- using an operand as the address of a byte or word;
- writing one operand to the address represented by the other;
- setting flags or a random register value before execution;
- verifying memory bytes, words, and flags;
- constructing zero-, one-, and two-operand instruction byte sequences;
- retaining selected injectors or verifiers between generated cases.

Byte operands used as addresses are interpreted as unsigned values (`0..255`). Word values and Integer instruction operands use the memory stub's configured byte order and optional per-byte bit reversal. Byte operands and opcode bytes remain unchanged.

### Retaining configuration

`run(...)` returns a cloned `TestRunner` for that instruction and clears transient configuration from the builder.

- `keepCurrentInjectorsAfterRun()` retains injectors configured so far.
- `keepCurrentVerifiersAfterRun()` retains verifiers configured so far.
- `clearAllVerifiers()` removes both transient and retained verifiers.

Call the retain method only after adding the configuration that should survive later `run(...)` calls.
Calling it again replaces the retained snapshot with the current configuration; it does not duplicate earlier callbacks.

## Generating operands

Random methods execute 25 cases by default. Change that process-wide value with `Generator.setRandomTestsCount(count)`. The count must be non-negative; `Generator` is not thread-safe.

| Family | Behavior |
| --- | --- |
| `forAll8bitBinary` | Runs the 32,896 unique pairs where the second unsigned value is greater than or equal to the first. |
| `forSome8bitBinary` | Runs a configurable number of random ordered byte pairs. |
| `forAll16bitBinary` | Runs the Cartesian product from the supplied starts through `0xFFFF`. |
| `forSome16bitBinary` | Runs random values uniformly within each supplied start-to-`0xFFFF` range. |
| `*BinaryWhichEqual` | Supplies the same value as both operands. |
| `*Binary* satisfying` | Restricts generated 16-bit values with predicates; random variants fail fast when a predicate has no match. |
| `*Unary` | Supplies the generated value as the first operand and zero as the second. |
| `forGivenOperandsAndSingleRun` | Executes exactly the supplied value or pair. |

Start values for 16-bit generators must be in `0..0xFFFF`. Be careful with exhaustive 16-bit binary generation: the full Cartesian product contains 4,294,967,296 cases.

## Memory and address-space behavior

`CpuRunner.ensureProgramSize(length)` grows program memory to cover both the requested length and `CPU.getAddressSpaceSize()`, preserving existing cells. This lets tests follow the CPU's declared address space instead of assuming a fixed 64 KiB memory.

The provided stubs are:

- `ByteMemoryStub` for byte cells;
- `ShortMemoryStub` for short cells.

Both extend emuLib's `AbstractMemoryContext`, so they implement `MemoryContext` from `net.emustudio.emulib.plugin.memory`.
Pass the required `Numbers.Strategy` (from `net.emustudio.emulib.number.Numbers`) to their constructors.

- Writes, `setMemory(...)` and `clear()` notify the registered `MemoryListener`s with `memoryChanged(from, to)`; the
  range covers the changed cells, or the whole memory after `setMemory(...)` and `clear()`.
- `read(address, count)` returns exactly `count` cells, and `write(address, values)` writes the whole array. Both throw
  `IndexOutOfBoundsException` when the range does not fit into the memory; the write then changes nothing.
- `peek(address)` reads a cell like `read(address)`.

`MemoryContext` has no size and cannot be cleared, so `MemoryStub` adds `getSize()`, `clear()`, `setMemory(short[])` and
`getWordReadingStrategy()`. `CpuRunner` takes the memory size from the stub. Give the same stub to the CPU as its
memory context, for example through a mocked context pool, and to the `CpuRunner`.

## Debugging

Useful builder methods include:

```java
test.printInjectingProcess()
    .printOperands()
    .printRegister(REG_A);
```

Flag rules added with `FlagsCheck.or(mask)` apply to every generated case. Conditional rules are recomputed for each case, so a flag that changes between set and clear does not retain its previous expectation.

`CpuRunner.reset()` calls `CPU.reset(0)`. The CPU then starts at address 0 and is ready to step; `TestRunner` calls it before every case.

`CpuRunner.step()` checks the run state returned by `CPU.step()`. The default expected state is `STATE_STOPPED_BREAK`, which `AbstractCPU` returns after an instruction that lets the CPU go on; use `expectRunState(...)` when testing a different outcome:

```java
cpuRunner.expectRunState(CPU.RunState.STATE_STOPPED_NORMAL);       // e.g. HALT
cpuRunner.expectRunState(CPU.RunState.STATE_STOPPED_BAD_INSTR);    // unknown instruction
cpuRunner.expectRunState(CPU.RunState.STATE_STOPPED_ADDR_FALLOUT); // memory access out of range
```

`AbstractCPU` does not throw from `step()`: it logs the exception of a failed instruction and returns `STATE_STOPPED_ADDR_FALLOUT` for an `IndexOutOfBoundsException` (also when it is the cause), otherwise `STATE_STOPPED_BAD_INSTR`. If another CPU throws an exception, the test fails with the original exception as its cause. CPU lifecycle notifications belong to the host and are not needed for instruction tests.

## Building

Gradle 9 requires JDK 17 or later to run this build; CI uses JDK 21. The compiled library still targets Java 11.

```bash
./gradlew test
./gradlew build
```

To build against a local emuLib checkout instead of the published snapshot, pass its path:

```bash
./gradlew -PemuLibPath=../emuLib build
```

Generate the C4 architecture documentation with:

```bash
./gradlew doc
```

The entry point is `docs/output/index.html`. Diagram rendering requires Graphviz (`dot`) on `PATH`. The source is in [`docs/index.adoc`](docs/index.adoc).

## Project links

- [CPU Test Suite source](https://github.com/emustudio/cpu-testsuite)
- [emuStudio CPU plug-in implementations](https://github.com/emustudio/emuStudio/tree/master/plugins/cpu)
- [Issue tracker](https://github.com/emustudio/cpu-testsuite/issues)

## License

GNU General Public License v3.0 or later. See [`LICENSE`](LICENSE).
