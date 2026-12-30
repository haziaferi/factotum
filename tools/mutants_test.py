"""What tools/mutants.py --together may conclude from its shared runs. Run from the repo root: python tools/mutants_test.py"""
import os
import random
import tempfile
import unittest

from mutants import apart, clashing, pairs, proved


class TogetherTest(unittest.TestCase):
    def test_every_mutant_has_a_pair_of_its_own(self):
        for count in range(1, 120):
            runs, places = pairs(count)
            self.assertEqual(count, len(set(places)))
            self.assertTrue(all(0 <= a < b < runs for a, b in places))

    def test_a_test_that_passes_in_one_of_its_runs_proves_nothing(self):
        self.assertFalse(proved((0, 1), [(1, 2)], failed={0}, unknown=set()))

    def test_a_test_that_did_not_run_in_one_of_its_runs_proves_nothing(self):
        self.assertFalse(proved((0, 1), [(1, 2)], failed={0}, unknown={1}))

    def test_a_failure_others_can_explain_in_both_runs_proves_nothing(self):
        self.assertFalse(proved((0, 1), [(0, 2), (1, 2)], failed={0, 1, 2}, unknown=set()))
        self.assertFalse(proved((0, 1), [(0, 2), (1, 2)], failed={0, 1}, unknown={2}))

    def test_two_mutants_that_name_the_same_test_are_both_proved(self):
        self.assertTrue(proved((0, 1), [(0, 2)], failed={0, 1, 2}, unknown=set()))
        self.assertTrue(proved((0, 2), [(0, 1)], failed={0, 1, 2}, unknown=set()))

    def test_no_survivor_is_ever_called_killed(self):
        """Whatever set of the others breaks a test, a mutant that does not break it is never proved to."""
        chance = random.Random(1)
        for _ in range(4000):
            _, places = pairs(chance.randint(2, 45))
            survivor = chance.choice(places)
            others = [p for p in places if p != survivor]
            killers = chance.sample(others, chance.randint(0, min(6, len(others))))
            unknown = {n for n in range(10) if chance.random() < 0.1}
            failed = {n for p in killers for n in p} - unknown
            self.assertFalse(proved(survivor, others, failed, unknown), (survivor, killers, unknown))

    def test_mutants_whose_places_overlap_never_share_a_run(self):
        with tempfile.TemporaryDirectory() as folder:
            path = os.path.join(folder, "Source.kt")
            with open(path, "w", encoding="utf-8") as source:
                source.write("".join("val v%d = %d\n" % (n, n) for n in range(30)))
            mutants = [("v%d" % n, path, "val v%d = " % n, "val v%d = -" % n, "task", set()) for n in range(30)]
            # Three more over lines of others: each takes the place of the one it lies on, or has its own taken.
            mutants += [("over v%d" % n, path, "v%d = %d\n" % (n, n), "v%d = 0\n" % n, "task", set()) for n in (3, 4, 20)]
            left, alone = apart(mutants)
            self.assertEqual({m[0] for m in mutants}, {m[0] for m in left} | alone)
            self.assertLessEqual(len(alone), 3)
            runs, places = pairs(len(left))
            for n in range(runs):
                self.assertEqual(set(), clashing([m for m, place in zip(left, places) if n in place]))


if __name__ == "__main__":
    unittest.main()
