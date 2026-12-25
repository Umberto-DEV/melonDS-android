"""Synthetic AndroidJUnitRunner transcripts. No connected device needed."""
import unittest
from check_instrumentation import check, CONDITIONAL


def event(name, code):
    cls, test = name.split("#")
    return (f"INSTRUMENTATION_STATUS: class={cls}\nINSTRUMENTATION_STATUS: test={test}\n"
            f"INSTRUMENTATION_STATUS_CODE: {code}\n")


def transcript(results):
    return "".join(event(name, 1) + event(name, code) for name, code in results) + (
        f"OK ({len(results)} tests)\n\nINSTRUMENTATION_CODE: -1\n")


class RunnerTest(unittest.TestCase):
    def setUp(self):
        self.rows = [("a.T#normal", 0)] + [(name, -4) for name in sorted(CONDITIONAL.values())]

    def test_exact_default(self):
        self.assertEqual((1, 7), check(transcript(self.rows), 1))

    def test_swap_skip_without_changing_counts(self):
        self.rows[:2] = [(self.rows[0][0], -4), (self.rows[1][0], 0)]
        with self.assertRaises(ValueError):
            check(transcript(self.rows), 1)

    def test_wrong_count_or_duplicate(self):
        for rows in (self.rows[:-1], self.rows + self.rows[:1], self.rows + [("b.T#extra", 0)]):
            with self.assertRaises(ValueError):
                check(transcript(rows), 1)

    def test_failure_truncation_or_unknown_status(self):
        valid = transcript(self.rows)
        for data in (valid[:-5], valid.replace("OK (8", "OK (9"),
                     valid.replace("CODE: 0", "CODE: -2"), valid.replace("CODE: -4", "CODE: -3"),
                     valid.replace("CODE: 1", "CODE: 42"), valid + valid):
            with self.assertRaises(ValueError):
                check(data, 1)

    def test_selected_case_must_run(self):
        name = CONDITIONAL["frontend"]
        self.assertEqual((1, 0), check(transcript([(name, 0)]), case="frontend"))
        for rows in ([(name, -4)], self.rows[:1]):
            with self.assertRaises(ValueError):
                check(transcript(rows), case="frontend")
