## Property tests

Property tests use lynx, live beside the unit tests in each module's `src/test`, and are named `*PropertyTest`. Tests don't pass a seed: `gradle.properties` sets it to 1, so every run uses the same inputs. Use the default iterations and steps unless a test clearly needs otherwise. The `Property tests` workflow runs them nightly with random seeds and 100 times the iterations. Replay a failure with `-Dlynx.seed=<seed>` and the same `-Dlynx.iterations.multiplier`.

Tests which need Android classes run on the JVM with Robolectric, so that CI and the nightly run include them.

Only write one where generated inputs can find something examples can't: a large space of inputs or operation sequences, such as round trips, parsers, geometry, and stateful structures. Do not write one for behavior the unit tests already cover, for simple field mappings, or for guards and state tables that a few examples can list in full.

Do not stub a mock in each iteration: a stubbed mock is never freed, so the nightly run runs out of memory. Use a fake, or create each stubbed mock once and reuse it. Create mocks with `stubOnly = true`.

The reader must be able to confirm the check is correct, so keep them very clean:
- The test name is the invariant: a backtick string stating what must always be true. Test one invariant per test
- Make the generated states and the invariant easy to see, using named generators and checks instead of long chains of conditions
- The test name states the invariant, so do not repeat it in a comment. Only comment a test for what the name cannot say, such as a tolerance, an unchecked case or a known bug
- Comment them well. Say on the class what is under test and what is generated, and on generators and checks what they produce, including any bias, tolerance, or excluded input and the reason for it.

When one fails, decide whether the code or the test is wrong before changing either.
