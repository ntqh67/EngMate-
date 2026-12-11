#!/usr/bin/env python3
"""Replace the 20 English Brehe lesson bodies with Vietnamese card-format adaptations (content version 5)."""
import argparse
import json
import re
from pathlib import Path

from expand_practice import build as expanded_build
from open_sources import ROOT
from pipeline import digest, write_json

SOURCE = Path(__file__).with_name('vietnamese-lesson-bodies.json')
VERSION = 5
FOOTER = ('Nguồn: phỏng theo Steven Brehe, Brehe’s Grammar Anatomy (2019), University of North Georgia Press. '
          'Bản tiếng Việt: nhóm EngMate, giấy phép CC BY-SA 4.0.')
# Same pattern as LessonContent.heading in the app: "Nhãn: …" opens a card.
HEADING = re.compile(r'^([^:•]{2,40}):\s*(.*)$')


def sections(content):
    """Mirror of LessonContent.parse: returns section titles, or raises if any text would render as a plain paragraph."""
    titles = []
    for raw in content.splitlines():
        line = raw.strip()
        if not line:
            continue
        match = None if line.startswith('•') else HEADING.match(line)
        if match:
            titles.append(match.group(1).strip())
        elif not titles:
            raise ValueError(f'Text before the first heading renders as plain text: {line[:60]}')
    return titles


def validate(order, body):
    titles = sections(body['content'])
    if len(titles) < 3:
        raise ValueError(f'Lesson {order}: needs at least 3 cards, got {titles}')
    if 'http' in body['content']:
        raise ValueError(f'Lesson {order}: URLs belong in provenance, not the body')
    examples = body['examples']
    if not 3 <= len(examples) <= 4 or any(not e['en'].strip() or not e['vi'].strip() for e in examples):
        raise ValueError(f'Lesson {order}: needs 3–4 examples, each with English and Vietnamese')


def build(source=None):
    source = source if source is not None else json.loads(SOURCE.read_text())
    _, previous = expanded_build()
    expected = {k: v for k, v in previous.items() if k[0] in ('grammar_lessons', 'grammar_catalog')}
    bodies = source['lessons']
    orders = {str(v['orderIndex']) for v in expected.values()}
    if set(bodies) != orders:
        raise ValueError(f'Bodies must cover exactly the published lessons: {sorted(orders ^ set(bodies))}')
    desired = {}
    for key, original in expected.items():
        data = {k: v for k, v in original.items() if k != 'contentHash'}
        data.update(contentVersion=VERSION, vietnameseBodies=source['dataset'])
        if key[0] == 'grammar_lessons':
            body = bodies[str(original['orderIndex'])]
            validate(original['orderIndex'], body)
            data['content'] = body['content'] + '\n' + FOOTER
            data['examples'] = body['examples']
            data['provenance'] = dict(original['provenance'],
                changes='Rewritten in Vietnamese by the EngMate team as structured lesson cards; '
                        'examples translated; adapted from the selected source chapter.')
        data['contentHash'] = digest(data)
        desired[key] = data
    return expected, desired


def plan(expected, desired, existing):
    operations = []
    for key, original in expected.items():
        actual = existing.get(key)
        if actual == desired[key]:
            continue
        if actual != original:
            raise ValueError(f'Missing or changed document: {key}')
        operations.append((key, desired[key]))
    return operations


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--execute', action='store_true')
    parser.add_argument('--project')
    parser.add_argument('--confirm-project')
    args = parser.parse_args()
    expected, desired = build()
    write_json(ROOT / 'docs/grammar/vietnamese-lesson-bodies-firestore.json',
               [dict(collection=k[0], id=k[1], data=v) for k, v in desired.items()])
    if not args.execute:
        print(f'DRY RUN: {len(desired)} updates (20 lessons + 20 catalog entries) to version {VERSION}; no network writes.')
        return
    if not args.project or args.confirm_project != args.project:
        parser.error('Provide --project and matching --confirm-project')
    import firebase_admin
    from firebase_admin import firestore
    firebase_admin.initialize_app(options={'projectId': args.project})
    db = firestore.client()
    refs = {k: db.collection(k[0]).document(k[1]) for k in expected}
    snapshots = {tuple(s.reference.path.split('/')): s for s in db.get_all(list(refs.values()))}
    operations = plan(expected, desired, {k: s.to_dict() for k, s in snapshots.items()})
    if operations:
        batch = db.batch()
        for key, data in operations:
            batch.update(refs[key], data, option=db.write_option(last_update_time=snapshots[key].update_time))
        batch.commit()
    for snapshot in db.get_all(list(refs.values())):
        key = tuple(snapshot.reference.path.split('/'))
        if snapshot.to_dict() != desired[key]:
            raise ValueError(f'Verification failed: {key}')
    print(f'Published and verified all {len(desired)} documents; {len(operations)} atomic updates.')


if __name__ == '__main__':
    main()
