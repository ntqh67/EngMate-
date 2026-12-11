import copy
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from rewrite_lessons import build, plan, sections, validate, VERSION


class RewriteLessonsTest(unittest.TestCase):
    def setUp(self):
        self.expected, self.desired = build()

    def test_every_lesson_becomes_vietnamese_cards(self):
        lessons = {k: v for k, v in self.desired.items() if k[0] == 'grammar_lessons'}
        self.assertEqual(20, len(lessons))
        for data in lessons.values():
            titles = sections(data['content'])
            self.assertGreaterEqual(len(titles), 4)  # 3+ teaching cards and the source card
            self.assertEqual('Nguồn', titles[-1])
            self.assertIn('CC BY-SA 4.0', data['content'])
            self.assertTrue(all(e['vi'] for e in data['examples']))
            self.assertNotIn('Source: Steven Brehe', data['content'])

    def test_catalog_and_lessons_move_to_the_new_version_so_the_app_refetches(self):
        self.assertEqual(40, len(self.desired))
        for key, data in self.desired.items():
            self.assertEqual(VERSION, data['contentVersion'])
            self.assertEqual(self.expected[key]['title'], data['title'])
            self.assertEqual(self.expected[key]['published'], data['published'])

    def test_text_outside_a_card_is_rejected(self):
        with self.assertRaises(ValueError):
            sections('Một đoạn văn không có tiêu đề.\nLưu ý: x')
        with self.assertRaises(ValueError):
            validate(1, {'content': 'A: 1\nB: 2\nC: 3', 'examples': [{'en': 'Hi.', 'vi': ''}] * 3})

    def test_bodies_must_match_the_published_lessons(self):
        source = __import__('json').loads(Path(__file__).resolve().parents[1].joinpath('vietnamese-lesson-bodies.json').read_text())
        del source['lessons']['101']
        with self.assertRaises(ValueError):
            build(source)

    def test_plan_updates_only_untouched_documents(self):
        self.assertEqual(40, len(plan(self.expected, self.desired, self.expected)))
        self.assertEqual([], plan(self.expected, self.desired, self.desired))
        changed = copy.deepcopy(self.expected)
        next(iter(changed.values()))['title'] = 'Edited by someone else'
        with self.assertRaises(ValueError):
            plan(self.expected, self.desired, changed)


if __name__ == '__main__':
    unittest.main()
