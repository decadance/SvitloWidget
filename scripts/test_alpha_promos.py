import tempfile
import unittest
from datetime import date, timedelta
from email import message_from_bytes, policy
from pathlib import Path

from alpha_promos import prepare


class PromoTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        root = Path(temp.name)
        self.people = root / "people.csv"
        self.codes = root / "codes.csv"
        self.output = root / "out"
        self.people.write_text("email\none@example.org\ntwo@example.org\n")
        self.codes.write_text("code\nFIRST01\nSECOND02\n")

    def generate(self):
        return prepare(self.people, self.codes, date.today() + timedelta(days=7), self.output)

    def test_private_links(self):
        self.assertEqual(self.generate(), 2)
        for i, (user, code, other) in enumerate([("one", "FIRST01", "SECOND02"), ("two", "SECOND02", "FIRST01")], 1):
            draft = (self.output / f"{i:04}.eml").read_bytes()
            msg = message_from_bytes(draft, policy=policy.default)
            self.assertEqual(str(msg["To"]), user + "@example.org")
            self.assertIn("https://play.google.com/redeem?code=" + code, msg.get_content())
            self.assertNotIn(other, msg.get_content())
        with self.assertRaises(FileExistsError):
            self.generate()

    def test_invalid_batches_create_no_drafts(self):
        for codes in ["A", "A\na", "A\n?bad"]:
            self.codes.write_text("code\n" + codes)
            with self.assertRaises(ValueError):
                self.generate()
            self.assertFalse(self.output.exists())

    def test_duplicate_recipients(self):
        self.people.write_text("email\none@example.org\nOne@example.org\n")
        with self.assertRaises(ValueError):
            self.generate()
        self.assertFalse(self.output.exists())


if __name__ == "__main__":
    unittest.main()
