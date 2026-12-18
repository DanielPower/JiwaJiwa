"""Tests for generate_art: prompt assembly, the paths it writes, and a run with the HTTP call stubbed."""

import base64
import io
import re
import json
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import generate_art as art  # noqa: E402

GUIDE = """
### Style block (fixed prefix)

```
Flat cut-paper illustration.
3:2 landscape.
```

### Negative prompt (fixed)

```
text, letters,
numbers
```
"""

CHARACTERS = """
### Alex

```
ALEX: young Canadian man, tall.
Messy hair.
ALEX, spring and autumn: Indigo hoodie.
ALEX, summer: soft blue T-shirt.
ALEX, winter outdoors, and inside shops (at home in winter, paste the spring and autumn line instead): Ochre parka.
ALEX, at work: T-shirt and apron.
```

### Alex's mom

```
ALEX'S MOM: Canadian woman, about 55.
```

### The manager

```
THE MANAGER: ramen shop owner.
THE MANAGER, at work: head towel.
```

### Kimura-san

```
KIMURA-SAN: woman, about 70.
KIMURA-SAN, indoors: cardigan.
KIMURA-SAN, summer: straw hat.
KIMURA-SAN, winter outdoors: long coat.
KIMURA-SAN, after his fall (Spring Next Door; add this to the indoors or
winter outdoors line): a cane.
```

### Sora

```
SORA: young man. [Only from Kenta's Village (August, Year 3) on: a camera on a strap.] [Only when arriving or
leaving: a huge duffel bag.]
SORA, spring and autumn: Ochre 55 (#B09A6A, beige) windbreaker over an Indigo T-shirt, chinos.
SORA, winter outdoors (indoors in winter, paste the spring and autumn line without the windbreaker instead): down coat.
```

### Miho

```
MIHO: young woman.
```
"""


def stub_story(chapters=()):
    """A Story over just [chapters], each story's in the order given; set its order to say how stories compare."""
    story = art.Story.__new__(art.Story)
    story.chapters, counts = {}, {}
    for c in chapters:
        sid = c.split("/")[0]
        story.chapters[c] = (sid, counts.get(sid, 0))
        counts[sid] = counts.get(sid, 0) + 1
    story.order = {c.split("/")[0]: (1, 0) for c in chapters}
    return story


class PromptTest(unittest.TestCase):
    def test_the_style_and_negative_blocks_are_read_whole_from_the_guide(self):
        style, negative = art.style_blocks(GUIDE)
        self.assertEqual("Flat cut-paper illustration. 3:2 landscape.", style)
        self.assertEqual("text, letters, numbers", negative)

    def test_a_character_sheet_has_its_base_and_each_variant_with_their_continuation_lines(self):
        sheets = art.character_sheets(CHARACTERS)
        self.assertEqual("ALEX: young Canadian man, tall. Messy hair.", sheets["ALEX"]["base"])
        self.assertIn("summer", sheets["ALEX"]["variants"])
        self.assertEqual({"ALEX", "ALEX'S MOM", "THE MANAGER", "KIMURA-SAN", "SORA", "MIHO"}, set(sheets))

    def test_a_variant_label_can_run_on_to_the_next_line(self):
        kimura = art.character_sheets(CHARACTERS)["KIMURA-SAN"]["variants"]
        label = "after his fall (Spring Next Door; add this to the indoors or winter outdoors line)"
        self.assertEqual(f"KIMURA-SAN, {label}: a cane.", kimura[label])
        self.assertEqual("KIMURA-SAN, winter outdoors: long coat.", kimura["winter outdoors"])

    def test_people_are_found_by_name_and_a_longer_name_isnt_also_a_shorter_one(self):
        sheets = art.character_sheets(CHARACTERS)
        self.assertEqual(["ALEX'S MOM"], art.people_in("Winter, Quebec: Alex's mom at the window.", sheets))
        self.assertEqual([], art.people_in("Alexander Street at night.", sheets))

    def test_someone_named_only_as_an_owner_isnt_in_the_scene(self):
        sheets = art.character_sheets(CHARACTERS)
        self.assertEqual(["ALEX"], art.people_in("Summer: Alex's suitcase by Kimura-san's door, Alex waving.", sheets))
        self.assertEqual([], art.people_in("Winter: Alex's old room, empty.", sheets))
        self.assertEqual(["MIHO"], art.people_in("Spring: a cherry petal on Miho's shoulder.", sheets))
        self.assertEqual([], art.people_in("Summer, the road up to the gate. No people.", sheets))

    def test_the_season_comes_from_the_opening_and_fall_only_as_a_season_word(self):
        self.assertEqual("winter", art.season_of("Winter, night, Kimura-san's house: Kimura-san, after his fall, sits."))
        self.assertEqual("winter", art.season_of("Winter, a snowy morning, the kitchen: snow falling past the window."))
        self.assertEqual("winter", art.season_of("Late winter, almost spring, a clear afternoon, the garden: tea."))
        self.assertEqual("autumn", art.season_of("Fall, evening, the park: leaves."))
        self.assertEqual("summer", art.season_of("August, evening, Kenta's village: the gate."))

    def test_the_place_is_the_first_place_word_in_the_opening(self):
        self.assertEqual("home", art.place_of("Winter, morning, the share house's table room, snow white outside the window: Alex."))
        self.assertEqual("outdoors", art.place_of("Winter, night, Shimokitazawa streets in front of the live house: Yuki."))
        self.assertEqual("transit", art.place_of("Winter, by day, inside the train to Narita: Alex and Yuki."))
        self.assertEqual("transit", art.place_of("Early spring, morning, Narita's arrivals lobby: Alex."))

    def lines(self, brief, name, job_id="", story=None):
        sheets = art.character_sheets(CHARACTERS)
        return art.character_block(name, sheets[name], brief, job_id, story or stub_story(), sheets).split("\n")

    def test_the_variant_follows_the_season_where_they_are_and_what_the_brief_says_of_them(self):
        self.assertEqual("ALEX, summer: soft blue T-shirt.", self.lines("Summer evening, the share house's porch: Alex.", "ALEX")[1])
        self.assertEqual("ALEX, at work: T-shirt and apron.", self.lines("Spring night, the ramen shop: Alex, at work, cooks.", "ALEX")[1])
        self.assertTrue(self.lines("Winter, morning, the street: Alex waves.", "ALEX")[1].startswith("ALEX, winter outdoors"))
        # At home in winter: the spring and autumn line, not the coat.
        self.assertEqual("ALEX, spring and autumn: Indigo hoodie.", self.lines("Winter, night, the share house's kitchen: Alex.", "ALEX")[1])
        # Their own words win over the place: in his coat at the front door.
        self.assertTrue(self.lines("Winter, the front door: Alex, in his winter coat, waits.", "ALEX")[1].startswith("ALEX, winter outdoors"))
        # "Kenta and Alex, in their coats": a cue after two names is both of theirs.
        sheets = art.character_sheets(CHARACTERS)
        self.assertIn("coat", art.cues_for("Winter, the front door: Miho and Alex, in their winter coats, wait.", sheets)["MIHO"])

    def test_kimura_sans_fall_is_added_to_his_indoors_or_winter_line(self):
        lines = self.lines("Winter, night, Kimura-san's house, the tatami room: Kimura-san, indoors, after his fall, sits.", "KIMURA-SAN")
        self.assertEqual(["KIMURA-SAN: woman, about 70.", "KIMURA-SAN, indoors: cardigan."], lines[:2])
        self.assertTrue(lines[2].startswith("KIMURA-SAN, after his fall"))

    def test_a_bracketed_line_is_kept_only_when_it_applies_and_its_brackets_go_either_way(self):
        story = stub_story(["new-housemate/the-new-guy", "kentas-village/the-five-oclock-news",
                            "kentas-village/packing-for-the-village", "kentas-village/the-gate"])
        story.order = {"new-housemate": (1, 4), "kentas-village": (1, 12)}
        early = self.lines("Spring, the genkan: Sora stands outside with his huge bag.", "SORA", "new-housemate/the-new-guy", story)[0]
        self.assertEqual("SORA: young man. A huge duffel bag.", early)
        # Kenta's Village before Sora packs his camera.
        no_camera = self.lines("Summer, the hill: Sora (no camera yet) looks up.", "SORA", "kentas-village/the-five-oclock-news", story)[0]
        self.assertEqual("SORA: young man.", no_camera)
        # Someone else's bag, or Sora just arrived somewhere, isn't his duffel.
        for brief in ("Spring, the studio: Sora, just arrived, waves.", "Spring, the street: Sora walks beside Alex, who carries a big bag."):
            self.assertEqual("SORA: young man.", self.lines(brief, "SORA", "new-housemate/the-new-guy", story)[0])
        later = self.lines("Summer, the hill: Sora looks up.", "SORA", "kentas-village/the-gate", story)[0]
        self.assertEqual("SORA: young man. A camera on a strap.", later)

    def test_sora_indoors_in_winter_takes_his_spring_line_without_the_windbreaker(self):
        line = self.lines("Winter, night, the table room: Sora, at home, reads.", "SORA")[1]
        self.assertEqual("SORA, spring and autumn: Indigo T-shirt, chinos.", line)

    def test_the_prompt_has_the_style_then_each_person_then_the_scene_then_what_to_avoid(self):
        prompt, people = art.build_prompt("Summer evening, the share house's porch: Kimura-san and Alex talk.", GUIDE, CHARACTERS)
        self.assertEqual(["KIMURA-SAN", "ALEX"], people)
        blocks = prompt.split("\n\n")
        self.assertEqual("Flat cut-paper illustration. 3:2 landscape.", blocks[0])
        self.assertEqual("KIMURA-SAN: woman, about 70.\nKIMURA-SAN, summer: straw hat.", blocks[1])
        self.assertEqual("ALEX: young Canadian man, tall. Messy hair.\nALEX, summer: soft blue T-shirt.", blocks[2])
        self.assertTrue(blocks[3].startswith("Summer evening, the share house's porch: KIMURA-SAN and ALEX talk."))
        self.assertTrue(blocks[3].endswith(art.NO_TEXT))
        self.assertEqual("Avoid: text, letters, numbers.", blocks[4])

    def test_reference_sheets_are_passed_where_one_is_kept(self):
        with tempfile.TemporaryDirectory() as tmp:
            Path(tmp, "kimura-san.png").write_bytes(b"png")
            refs = art.reference_images(["ALEX", "KIMURA-SAN"], Path(tmp))
            self.assertEqual([(Path(tmp, "kimura-san.png"), "image/png")], refs)


class RealBriefsTest(unittest.TestCase):
    """The lines the real briefs get, from docs/art and the stories as they are: the cases a review found wrong."""

    @classmethod
    def setUpClass(cls):
        cls.sheets = art.character_sheets(art.CHARACTERS.read_text())
        cls.story = art.Story()
        cls.jobs = {j["id"]: j for j in art.foundation_jobs(kinds=("foundation", "prologue"))}
        cls.tests = {j["id"]: j for j in art.test_set_jobs(art.STYLE_GUIDE.read_text())}

    def chosen(self, job):
        """Each person in the job's scene, with the start of each variant label chosen for them."""
        brief, cues = job["brief"], art.cues_for(job["brief"], self.sheets)
        return {
            name: [label.split(" (")[0] for label in art.choose(
                name, self.sheets[name], cues.get(name, set()), art.season_of(brief), art.place_of(brief), job["id"], self.story)]
            for name in art.people_in(brief, self.sheets)
        }

    def base(self, job_id, name):
        brief = self.jobs[job_id]["brief"]
        return art.character_block(name, self.sheets[name], brief, job_id, self.story, self.sheets).split("\n")[0]

    def test_yuki_dressed_for_the_stage_gets_her_stage_line(self):
        for job_id in ("messages-from-canada/the-festival-video", "new-housemate/on-stage", "the-band/the-last-band",
                       "the-band/summer-snow", "the-band/the-winner", "the-band/summer-night",
                       "yukis-song/nothing-goes-right", "yukis-song/without-the-mic", "yukis-song/just-in-time",
                       "yukis-song/next-year", "yukis-song/the-song", "yukis-song/welcome-back"):
            self.assertEqual(["on stage"], self.chosen(self.jobs[job_id])["YUKI"], job_id)

    def test_soras_camera_starts_when_he_packs_it_and_his_duffel_is_only_his_own(self):
        for job_id in ("kentas-village/the-five-oclock-news", "kentas-village/dad-hurt-his-leg",
                       "kentas-village/then-ill-drive", "kentas-village/not-a-town"):
            self.assertNotIn("camera", self.base(job_id, "SORA"), job_id)
        self.assertIn("camera", self.base("kentas-village/packing-for-the-village", "SORA"))
        for job_id in ("new-housemate/open-mic", "the-band/the-video", "yukis-song/next-year", "yukis-song/the-song"):
            self.assertNotIn("duffel", self.base(job_id, "SORA"), job_id)
        for job_id in ("new-housemate", "new-housemate/the-new-guy", "new-housemate/alexs-room"):
            self.assertIn("duffel", self.base(job_id, "SORA"), job_id)

    def test_no_coat_on_no_one_else_and_a_named_line_are_followed(self):
        for job_id in ("yukis-song/after-the-show", "yukis-song/meeting-alex"):
            self.assertEqual(["spring and autumn"], self.chosen(self.jobs[job_id])["ALEX"], job_id)
        self.assertEqual({"ALEX'S MOM": ["winter outdoors"]}, self.chosen(self.jobs["messages-from-canada/hokkaido-or-canada"]))
        self.assertEqual(["spring outdoors"], self.chosen(self.jobs["white-car/a-little-every-day"])["KIMURA-SAN"])
        self.assertEqual(["winter outdoors"], self.chosen(self.jobs["new-year/top-to-bottom"])["SORA"])

    def test_no_prompt_carries_a_note_meant_for_whoever_pastes_the_lines(self):
        guide, characters = art.STYLE_GUIDE.read_text(), art.CHARACTERS.read_text()
        for job in list(self.jobs.values()) + list(self.tests.values()):
            prompt, _ = art.build_prompt(job["brief"], guide, characters, job["id"], self.story)
            for note in ("paste", "add this", "only the New Year", "any season, even summer"):
                self.assertNotIn(note, prompt, job["id"])
        prompt, _ = art.build_prompt(self.tests["spring-next-door/on-his-steps"]["brief"], guide, characters,
                                     "spring-next-door/on-his-steps", self.story)
        self.assertIn("YUKI, winter outdoors: hair", prompt)
        self.assertNotIn("worn open", prompt)

    def test_the_test_sets_scenes_are_the_guides_table_word_for_word(self):
        guide, characters = art.STYLE_GUIDE.read_text(), art.CHARACTERS.read_text()
        for job_id, job in self.tests.items():
            prompt, _ = art.build_prompt(job["brief"], guide, characters, job_id, self.story)
            self.assertEqual(" ".join(job["brief"].split()) + " " + art.NO_TEXT, prompt.split("\n\n")[-2], job_id)

    def test_the_first_test_set_gets_the_lines_its_scenes_call_for(self):
        expected = {
            "arrival/im-here": {"ALEX": ["spring and autumn"]},
            "arrival/narita": {"ALEX": ["spring and autumn"]},
            "ramen-night/the-ticket-machine": {"ALEX": ["spring and autumn"], "YUKI": ["spring and autumn"]},
            "share-house/morning": {"ALEX": ["spring and autumn"], "KENTA": ["hair up to Spring Next Door 25", "at home"]},
            "share-house/spring": {"YUKI": ["spring and autumn"], "ALEX": ["spring and autumn"], "KENTA": ["hair up to Spring Next Door 25", "at home"]},
            "new-housemate/the-new-guy": {"SORA": ["spring and autumn"], "YUKI": ["spring and autumn"]},
            "the-band/the-studio": {"DAICHI": ["spring to autumn"], "RIN": ["summer"], "YUKI": ["summer"]},
            "spring-next-door/on-his-steps": {"KIMURA-SAN": ["winter outdoors"], "MARU": [], "YUKI": ["winter outdoors, and inside shops, stations and trains, the coat worn open and the scarf loosened"]},
            "kentas-village/the-gate": {},
            "the-letter/the-letter": {"KIMURA-SAN": ["summer"], "MARU": []},
        }
        for chapter_id, people in expected.items():
            self.assertEqual(people, self.chosen(self.tests[chapter_id]), chapter_id)

    def test_owners_aren_t_drawn_into_their_places(self):
        self.assertEqual({}, self.chosen(self.jobs["kentas-village/the-gate"]))
        self.assertNotIn("ALEX", self.chosen(self.jobs["new-housemate/alexs-room"]))
        self.assertNotIn("TANAKA-SAN", self.chosen(self.jobs["kentas-first-job/lunch"]))
        self.assertNotIn("KENTA", self.chosen(self.jobs["new-year/two-more-weeks"]))

    def test_kenta_always_has_a_hair_line_and_a_clothes_line_and_short_hair_from_a_big_place(self):
        for job in self.jobs.values():
            kenta = self.chosen(job).get("KENTA")
            if kenta is not None:
                self.assertEqual(2, len(kenta), job["id"])
                short = self.story.on_or_after(job["id"], "spring-next-door/a-big-place")
                self.assertEqual("hair from Spring Next Door 26 on" if short else "hair up to Spring Next Door 25", kenta[0], job["id"])

    def test_winter_scenes_dress_people_for_where_they_are(self):
        steps = self.chosen(self.jobs["spring-next-door/on-his-steps"])
        self.assertEqual(["winter outdoors"], steps["KIMURA-SAN"])
        getting_ready = self.chosen(self.jobs["spring-next-door/getting-ready"])
        self.assertTrue(getting_ready["SORA"][0].startswith("winter outdoors"))
        self.assertEqual(["winter outdoors", "after his fall"], getting_ready["KIMURA-SAN"])
        # Snow falling past the kitchen window is winter at home, not autumn.
        self.assertEqual(["spring and autumn"], self.chosen(self.jobs["share-house/goodbye"])["ALEX"])

    def test_the_manager_is_at_work_at_his_counter(self):
        self.assertEqual(["at work"], self.chosen(self.jobs["ramen-night/the-manager"])["THE MANAGER"])

    def test_everyone_with_variant_lines_gets_one(self):
        for job in self.jobs.values():
            for name, labels in self.chosen(job).items():
                if self.sheets[name]["variants"] and name not in ("MIHO'S MOM", "ALEX'S MOM"):
                    self.assertTrue(labels, f"{job['id']}: {name} has no clothes")

    def test_the_default_run_includes_the_kana_prologue(self):
        self.assertIn("kana-prologue", self.jobs)
        self.assertEqual(["foundation", "prologue"], art.parse(["--dry-run"]).kind)

    def test_the_test_set_is_each_row_s_scene_drawn_as_masters_only(self):
        jobs = art.test_set_jobs(art.STYLE_GUIDE.read_text(), runs=4, masters=Path("/m"))
        self.assertEqual(48, len(jobs))
        self.assertEqual(Path("/m/test-set/arrival--im-here-4.png"), jobs[3]["out"])
        self.assertTrue(jobs[0]["brief"].startswith("Early spring, morning, Narita's arrivals lobby"))


class StoriesTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        series = Path(self.tmp.name)
        (series / "arrival").mkdir()
        (series / "other").mkdir()
        (series / "library").mkdir()
        (series / "arrival" / "story.json").write_text(json.dumps({"kind": "foundation", "image": "Cover brief.", "chapters": ["narita", "other/moved", "same-room"]}))
        (series / "arrival" / "narita.json").write_text(json.dumps({"image": "Narita brief."}))
        (series / "arrival" / "same-room.json").write_text(json.dumps({"image_shared": "arrival/narita"}))
        (series / "other" / "moved.json").write_text(json.dumps({"image": "Moved brief."}))
        (series / "library" / "story.json").write_text(json.dumps({"kind": "library", "image": "Lib.", "chapters": []}))
        self.series = series

    def tearDown(self):
        self.tmp.cleanup()

    def test_each_foundation_cover_and_chapter_is_a_job_and_a_shared_image_is_skipped(self):
        jobs = art.foundation_jobs(self.series)
        self.assertEqual([("story", "arrival"), ("chapter", "arrival/narita"), ("chapter", "other/moved")], [(j["kind"], j["id"]) for j in jobs])

    def test_the_output_is_where_the_app_reads_it(self):
        jobs = {j["id"]: j for j in art.foundation_jobs(self.series)}
        assets = art.ROOT / "app" / "src" / "main" / "assets"
        self.assertEqual(assets / "art" / "chapter" / "arrival" / "narita.webp", jobs["arrival/narita"]["out"])
        self.assertEqual(assets / "art" / "story" / "arrival.webp", jobs["arrival"]["out"])
        self.assertEqual((480, 320), art.SIZES["chapter"])
        self.assertEqual((960, 640), art.SIZES["story"])

    def test_only_and_force_pick_the_jobs(self):
        jobs = art.foundation_jobs(self.series)
        with tempfile.TemporaryDirectory() as tmp:
            done = Path(tmp, "narita.webp")
            done.write_bytes(b"x")
            jobs[1]["out"] = done
            self.assertEqual(["arrival", "other/moved"], [j["id"] for j in art.select(jobs, set(), force=False)])
            self.assertEqual(["arrival/narita"], [j["id"] for j in art.select(jobs, {"arrival/narita"}, force=True)])
            self.assertEqual([], [j["id"] for j in art.select(jobs, {"arrival/narita"}, force=False)])
            with self.assertRaises(SystemExit):
                art.select(jobs, {"arrival/nowhere"}, force=False)


class GeminiTest(unittest.TestCase):
    def test_the_request_carries_the_prompt_the_references_and_a_3_2_image(self):
        with tempfile.TemporaryDirectory() as tmp:
            ref = Path(tmp, "alex.png")
            ref.write_bytes(b"\x89PNG")
            body = art.request_body("Draw it.", [(ref, "image/png")])
        self.assertEqual(art.MODEL, body["model"])
        self.assertEqual({"type": "text", "text": "Draw it."}, body["input"][0])
        self.assertEqual({"type": "image", "mime_type": "image/png", "data": base64.b64encode(b"\x89PNG").decode()}, body["input"][1])
        self.assertEqual("3:2", body["response_format"]["aspect_ratio"])

    def test_the_image_is_taken_from_the_model_output_step(self):
        reply = {"steps": [{"type": "thinking"}, {"type": "model_output", "content": [{"type": "text", "text": "ok"}, {"type": "image", "data": base64.b64encode(b"img").decode()}]}]}
        self.assertEqual(b"img", art.image_from(reply))
        with self.assertRaises(RuntimeError):
            art.image_from({"steps": []})

    def test_the_key_is_read_from_its_file_and_an_empty_one_is_refused(self):
        with tempfile.TemporaryDirectory() as tmp:
            key = Path(tmp, "gemini.key")
            key.write_text(" secret-value \n")
            self.assertEqual("secret-value", art.read_key(key))
            key.write_text("")
            with self.assertRaises(SystemExit):
                art.read_key(key)


class DryRunTest(unittest.TestCase):
    def test_a_dry_run_prints_each_prompt_and_calls_nothing(self):
        out = io.StringIO()

        def no_call(*_):
            raise AssertionError("a dry run called Gemini")

        failed = art.run(art.parse(["--dry-run", "--ref-dir", tempfile.gettempdir(), "--only", "arrival", "--only", "arrival/narita"]), poster=no_call, writer=no_call, out=out)
        self.assertEqual([], failed)
        text = out.getvalue()
        self.assertIn("story arrival -> app/src/main/assets/art/story/arrival.webp", text)
        self.assertIn("chapter arrival/narita -> app/src/main/assets/art/chapter/arrival/narita.webp", text)
        self.assertIn("ALEX: ", text)
        self.assertIn("Flat cut-paper illustration", text)


class RunTest(unittest.TestCase):
    """A whole run over the real stories, with Gemini and the encoder stubbed, writing nothing in the repo."""

    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        tmp = Path(self.tmp.name)
        self.key = tmp / "gemini.key"
        self.key.write_text("not-a-real-key")
        self.masters = tmp / "masters"
        self.outputs = tmp / "out"
        self.old = (art.chapter_path, art.cover_path)
        art.chapter_path = lambda i: self.outputs / "chapter" / f"{i}.webp"
        art.cover_path = lambda i: self.outputs / "story" / f"{i}.webp"

    def tearDown(self):
        art.chapter_path, art.cover_path = self.old
        self.tmp.cleanup()

    def args(self, *extra):
        return art.parse(["--key-file", str(self.key), "--masters", str(self.masters), "--ref-dir", self.tmp.name, *extra])

    def test_a_run_posts_each_prompt_keeps_the_master_and_writes_the_shipped_image(self):
        posted, written = [], []

        def poster(body, key):
            posted.append((body, key))
            return {"steps": [{"type": "model_output", "content": [{"type": "image", "data": base64.b64encode(b"master").decode()}]}]}

        def writer(master, out, size):
            written.append((master, out, size))

        out = io.StringIO()
        art.run(self.args("--only", "arrival/narita"), poster=poster, writer=writer, out=out)
        self.assertEqual(1, len(posted))
        self.assertEqual("not-a-real-key", posted[0][1])
        self.assertNotIn("not-a-real-key", out.getvalue())
        self.assertEqual([(b"master", self.outputs / "chapter" / "arrival/narita.webp", (480, 320))], written)
        self.assertEqual(b"master", (self.masters / "chapter" / "arrival" / "narita.png").read_bytes())

    def test_an_image_with_a_file_is_skipped_unless_forced(self):
        target = self.outputs / "chapter" / "arrival" / "narita.webp"
        target.parent.mkdir(parents=True)
        target.write_bytes(b"done")
        calls = []
        reply = {"steps": [{"type": "model_output", "content": [{"type": "image", "data": base64.b64encode(b"m").decode()}]}]}
        art.run(self.args("--only", "arrival/narita"), poster=lambda b, k: calls.append(b) or reply, writer=lambda *_: None, out=io.StringIO())
        self.assertEqual([], calls)
        art.run(self.args("--only", "arrival/narita", "--force"), poster=lambda b, k: calls.append(b) or reply, writer=lambda *_: None, out=io.StringIO())
        self.assertEqual(1, len(calls))

    def reply(self, data=b"master"):
        return {"steps": [{"type": "model_output", "content": [{"type": "image", "data": base64.b64encode(data).decode()}]}]}

    def test_a_429_or_5xx_is_tried_again_after_retry_after_or_a_growing_wait(self):
        answers = [art.GeminiError("429", retry=True, wait=7), art.GeminiError("503", retry=True), self.reply()]
        waits = []

        def poster(body, key):
            answer = answers.pop(0)
            if isinstance(answer, Exception):
                raise answer
            return answer

        failed = art.run(self.args("--only", "arrival/narita"), poster=poster, writer=lambda *_: None, out=io.StringIO(), sleep=waits.append)
        self.assertEqual([], failed)
        self.assertEqual([7, 10], waits)

    def test_a_failed_image_is_listed_and_the_run_goes_on_but_stops_after_three_in_a_row(self):
        calls = []

        def poster(body, key):
            calls.append(body)
            raise art.GeminiError("400: bad request")

        out = io.StringIO()
        failed = art.run(self.args("--only", "arrival/narita", "--only", "arrival/out-the-window", "--only", "arrival/tokyo", "--only", "arrival/which-way"),
                         poster=poster, writer=lambda *_: None, out=out, sleep=lambda _: None)
        self.assertEqual(3, len(calls))
        self.assertEqual(3, len(failed))
        self.assertIn("stopping: 3 failures in a row", out.getvalue())
        self.assertIn("failed (run again to retry them): arrival/narita", out.getvalue())

    def test_a_reply_with_no_image_isn_t_paid_for_twice(self):
        calls = []
        failed = art.run(self.args("--only", "arrival/narita"), poster=lambda b, k: calls.append(b) or {"steps": []},
                         writer=lambda *_: None, out=io.StringIO(), sleep=lambda _: None)
        self.assertEqual(1, len(calls))
        self.assertEqual(["arrival/narita"], [j["id"] for j in failed])

    def test_a_kept_master_is_cut_again_rather_than_drawn_again(self):
        master = self.masters / "chapter" / "arrival" / "narita.png"
        master.parent.mkdir(parents=True)
        master.write_bytes(b"kept")
        written = []

        def no_call(*_):
            raise AssertionError("paid for an image it had")

        art.run(self.args("--only", "arrival/narita"), poster=no_call, writer=lambda m, o, s: written.append(m), out=io.StringIO())
        self.assertEqual([b"kept"], written)

    def test_the_test_set_keeps_a_master_for_each_run_and_ships_nothing(self):
        written = []
        art.run(self.args("--test-set", "--runs", "2", "--only", "arrival/im-here"), poster=lambda b, k: self.reply(),
                writer=lambda *a: written.append(a), out=io.StringIO())
        self.assertEqual([], written)
        self.assertEqual(["arrival--im-here-1.png", "arrival--im-here-2.png"], sorted(p.name for p in (self.masters / "test-set").iterdir()))

    def test_after_four_tries_the_image_is_given_up_on(self):
        calls, waits = [], []

        def poster(body, key):
            calls.append(body)
            raise art.GeminiError("503", retry=True)

        failed = art.run(self.args("--only", "arrival/narita"), poster=poster, writer=lambda *_: None, out=io.StringIO(), sleep=waits.append)
        self.assertEqual(4, len(calls))
        self.assertEqual([5, 10, 20], waits)
        self.assertEqual(["arrival/narita"], [j["id"] for j in failed])

    def test_a_success_starts_the_count_of_failures_in_a_row_again(self):
        answers = [False, False, True, False, False]

        def poster(body, key):
            if not answers.pop(0):
                raise art.GeminiError("400: bad request")
            return self.reply()

        out = io.StringIO()
        ids = ["arrival/narita", "arrival/out-the-window", "arrival/tokyo", "arrival/which-way", "arrival/im-here"]
        failed = art.run(self.args(*[a for i in ids for a in ("--only", i)]), poster=poster, writer=lambda *_: None, out=out, sleep=lambda _: None)
        self.assertEqual([], answers)
        self.assertEqual(4, len(failed))
        self.assertNotIn("stopping", out.getvalue())

    def test_a_cut_off_reply_is_tried_again(self):
        import http.client
        old = art.urllib.request.urlopen

        def urlopen(*_, **__):
            raise http.client.IncompleteRead(b"{")

        art.urllib.request.urlopen = urlopen
        try:
            with self.assertRaises(art.GeminiError) as caught:
                art.post({}, "not-a-real-key")
        finally:
            art.urllib.request.urlopen = old
        self.assertTrue(caught.exception.retry)
        self.assertNotIn("not-a-real-key", str(caught.exception))

    def test_bytes_that_wont_cut_are_listed_and_a_bad_master_is_drawn_again(self):
        def bad_writer(*_):
            raise ValueError("not an image")

        failed = art.run(self.args("--only", "arrival/narita"), poster=lambda b, k: self.reply(), writer=bad_writer, out=io.StringIO())
        self.assertEqual(["arrival/narita"], [j["id"] for j in failed])
        calls, written = [], []

        def writer(master, out, size):
            if master == b"master" and not calls:
                raise ValueError("cut off")
            written.append(master)

        failed = art.run(self.args("--only", "arrival/narita"), poster=lambda b, k: calls.append(b) or self.reply(b"new"),
                         writer=writer, out=io.StringIO())
        self.assertEqual([], failed)
        self.assertEqual(1, len(calls))
        self.assertEqual([b"new"], written)

    def test_a_story_selects_its_cover_and_every_chapter(self):
        out = io.StringIO()
        art.run(art.parse(["--dry-run", "--story", "arrival"]), out=out)
        drawn = re.findall(r"^=== \S+ (\S+) (\S+)", out.getvalue(), re.M)
        self.assertEqual(("story", "arrival"), drawn[0])
        # Its chapters as the story lists them, one kept from another story's folder too.
        ids = [i for _, i in drawn]
        self.assertTrue({"arrival/narita", "arrival/ramen", "wrong-room/wrong-room"} <= set(ids))
        self.assertNotIn("ramen-night", " ".join(ids))

    def test_a_key_file_inside_the_repo_is_refused(self):
        with self.assertRaises(SystemExit):
            art.read_key(art.ROOT / "tools" / "art" / "generate_art.py")

    def test_a_real_run_needs_a_key_file(self):
        with self.assertRaises(SystemExit):
            art.parse(["--only", "arrival"])


if __name__ == "__main__":
    unittest.main()
