"""Runs the mod's Lua in the interpreter the game uses (LuaJIT) against a fake game.

    pip install lupa
    python -m unittest discover -s tools/mod-tests
"""
import json
import math
import re
import struct
import unittest
from pathlib import Path

from lupa.luajit21 import LuaRuntime

ROOT = Path(__file__).resolve().parents[2]
MOD = ROOT / "BeamNG-Mod"
MAIN = MOD / "lua/ge/extensions/remotecontrolpro/main.lua"
PROTOCOL_KT = ROOT / "Android/Udpsteering/app/src/main/java/com/beamng/remotecontrol/protocol/ModProtocol.kt"

CRUISE, DOORS_OPEN, HORN = 1 << 26, 1 << 16, 1 << 2
A, B = "192.168.1.10", "192.168.1.11"


def control(steering=0.0, throttle=0.0, brake=0.0, clutch=0.0, handbrake=0.0, buttons=0, look=(0.0, 0.0), menu=0):
    return struct.pack("<3sB5fI2fI", b"RCP", 1, steering, throttle, brake, clutch, handbrake, buttons, *look, menu)


class Game:
    def __init__(self):
        self.lua = LuaRuntime(encoding=None)
        self.lua.execute((Path(__file__).parent / "fake_game.lua").read_bytes())
        self.g = self.lua.globals()[b"G"]
        self.mod = self.lua.execute(MAIN.read_bytes())
        self.lua.globals()[b"remotecontrolpro_main"] = self.mod
        assert self.mod[b"onExtensionLoaded"]() is True

    def car(self, vid, player):
        return self.lua.eval(b"G.addVehicle")(vid, player)

    def packet(self, data, ip=A, port=5000):
        self.g[b"inbox"][len(self.g[b"inbox"]) + 1] = self.lua.table(data, ip.encode(), port)

    def frame(self, ms=16):
        self.g[b"now"] = self.g[b"now"] + ms
        self.mod[b"onUpdate"](ms / 1000)

    def connect(self, ip=A, name=b"Phone"):
        self.packet(b"RCP?|1|" + name, ip)
        self.frame()

    def send(self, ip=A, **kw):
        self.packet(control(**kw), ip)
        self.frame()

    def sent(self, prefix, ip=A):
        return [m[1] for m in self.g[b"sent"].values() if m[1].startswith(prefix) and m[2] == ip.encode()]

    def queued(self, car, text):
        return [c for c in car[b"queued"].values() if text in c]

    def emitted(self, kind, index):
        return [(e[b"action"], e[b"value"]) for e in self.g[b"emitted"].values() if e[b"kind"] == kind and e[b"index"] == index]


class HandshakeTest(unittest.TestCase):
    def test_hello_is_answered_with_the_version_in_modinfo(self):
        game = Game()
        game.connect()
        version = json.loads((MOD / "modinfo.json").read_text("utf-8"))["version"]
        reply = game.sent(b"RCP!")[0].decode().split("|")
        self.assertEqual(["RCP!", "1"], reply[:2])
        self.assertEqual(version, reply[3])

    def test_controls_from_a_phone_that_never_said_hello_are_ignored(self):
        game = Game()
        game.send(throttle=1.0)
        self.assertEqual([], game.emitted(b"axis", 1))

    def test_garbage_does_not_stop_the_mod(self):
        game = Game()
        game.connect()
        for junk in (b"", b"RCP", b"RCP?", b"RCP?|x|y", b"RCP?|1", b"\x00" * 40, b"RCP\x02" + b"\xff" * 36, b"RCP\x01" + b"\xff" * 30):
            game.packet(junk)
            game.frame()
        game.send(throttle=0.5)
        self.assertEqual((b"change", 0.5), game.emitted(b"axis", 1)[-1])


class NanTest(unittest.TestCase):
    """LuaJIT stores nil, booleans and pointers as NaNs, so a NaN off the wire can turn into one."""

    PATTERNS = (0x7FC00000, 0xFFC00000, 0xFFF00000, 0xFFF40000, 0xFFF80000, 0xFFFC0000, 0xFFFFFFFF, 0x7F800000, 0xFF800000)

    def test_no_nan_pattern_reaches_the_game(self):
        for bits in self.PATTERNS:
            with self.subTest(hex(bits)):
                game = Game()
                game.car(7, 0)
                game.connect()
                game.packet(struct.pack("<3sB5IIIII", b"RCP", 1, *[bits] * 5, 0, bits, bits, 0))
                game.frame()
                values = [game.emitted(b"axis", axis)[-1][1] for axis in range(5)]
                self.assertEqual([0.5, 0, 0, 0, 0], values)

    def test_ordinary_values_pass_unchanged(self):
        game = Game()
        game.connect()
        game.send(steering=-0.5, throttle=0.25, brake=1.0, clutch=0.75, handbrake=0.125)
        self.assertEqual([0.25, 0.25, 1.0, 0.75, 0.125], [game.emitted(b"axis", a)[-1][1] for a in range(5)])


class PhoneNameTest(unittest.TestCase):
    """The game compiles its messages as web page templates: markup in a name would run on the PC."""

    def names_seen_by_the_game(self, name):
        game = Game()
        game.connect(name=name)
        return [game.g[b"devices"][1], game.g[b"ui"][1][2][b"msg"].removeprefix(b"Phone connected: ")]

    def test_markup_never_reaches_the_game(self):
        for name in (b"<img src=x onerror=a()>", b"{{a}}", b"[url=x]y[/url]", b"*b* @:c", b'"\'`\\&;', b"\x00\n\xff"):
            with self.subTest(name):
                for seen in self.names_seen_by_the_game(name):
                    self.assertRegex(seen, rb"^[A-Za-z0-9 ._()-]+$")

    def test_real_device_names_stay_as_they_are(self):
        for name in (b"Xiaomi M2006C3MG", b"samsung SM-G991B", b"Google Pixel 8 (Pro)"):
            self.assertEqual([name, name], self.names_seen_by_the_game(name))

    def test_no_name_is_called_phone(self):
        self.assertEqual([b"Phone", b"Phone"], self.names_seen_by_the_game(b""))


class AxisTest(unittest.TestCase):
    def test_axes_stay_in_range_whatever_arrives(self):
        game = Game()
        game.connect()
        for bad in (math.nan, math.inf, -math.inf, 1e30, -5.0):
            game.send(steering=bad, throttle=bad, brake=bad, clutch=bad, handbrake=bad)
        for axis in range(5):
            for _, value in game.emitted(b"axis", axis):
                self.assertTrue(0.0 <= value <= 1.0, (axis, value))

    def test_a_phone_that_goes_quiet_lets_go_of_everything(self):
        game = Game()
        game.connect()
        game.send(throttle=1.0, buttons=HORN)
        game.frame(ms=11000)
        self.assertEqual((b"change", 0), game.emitted(b"axis", 1)[-1])
        self.assertEqual((b"up", 0), game.emitted(b"button", 2)[-1])


class CruiseTest(unittest.TestCase):
    """The cruise command itself, run in a second interpreter as the car would."""

    def press(self, game, ip=A):
        game.send(ip=ip, buttons=CRUISE)
        game.send(ip=ip, buttons=0)

    def test_one_press_asks_the_car_once(self):
        game = Game()
        car = game.car(7, 0)
        game.connect()
        for _ in range(5):
            game.send(buttons=CRUISE)
        self.assertEqual(1, len(game.queued(car, b"holdCurrentSpeed")))

    def test_each_phone_toggles_its_own_car(self):
        game = Game()
        first, second = game.car(7, 0), game.car(8, 1)
        game.connect(A)
        game.connect(B, b"Second")
        self.press(game, B)
        self.assertEqual(0, len(game.queued(first, b"holdCurrentSpeed")))
        self.assertEqual(1, len(game.queued(second, b"holdCurrentSpeed")))

    def test_a_scenario_that_forbids_cruise_control_is_respected(self):
        game = Game()
        car = game.car(7, 0)
        game.connect()
        game.g[b"blocked"][b"set_cc_speed"] = True
        self.press(game)
        self.assertEqual(0, len(game.queued(car, b"holdCurrentSpeed")))

    def test_the_command_switches_on_then_off(self):
        game = Game()
        car = game.car(7, 0)
        game.connect()
        self.press(game)
        command = game.queued(car, b"holdCurrentSpeed")[0]
        vehicle = LuaRuntime(encoding=None)
        vehicle.execute(b"""
            on, reports = false, {}
            local cc = {getConfiguration = function() return {isEnabled = on} end,
                        holdCurrentSpeed = function() on = true end, setEnabled = function(v) on = v end}
            extensions = {cruiseControl = cc, use = function() return cc end, isExtensionLoaded = function() return true end}
            controller = {getController = function() end, getControllersByType = function() return {} end}
            electrics, v = {values = {maxrpm = 6000}}, {data = {input = {steeringWheelLock = 450}}}
            obj = {getId = function() return 7 end, queueGameEngineLua = function(_, s) reports[#reports + 1] = s end}
        """)
        for expected in (True, False, True):
            vehicle.execute(command)
            self.assertIs(expected, vehicle.globals()[b"on"])
            # What the car reports goes through the mod and out to the phone.
            game.lua.execute(vehicle.eval(b"reports[#reports]"))
            features = int(game.sent(b"RCPV")[-1].split(b"|")[4])
            self.assertEqual(expected, features & 8 != 0)

    def test_the_game_action_is_not_bound_as_well(self):
        bindings = json.loads((MOD / "settings/inputmaps/bngremotectrlprov2.json").read_text("utf-8"))["bindings"]
        self.assertNotIn("button26", [b["control"] for b in bindings])


class ReleasedWheelTest(unittest.TestCase):
    """The wheel's physics, run as the vehicle runs it: 200 torque updates a second."""

    def car(self, lock=450, steering=0.0):
        code = re.search(r"local VEHICLE_WHEEL_ON = \[\[(.*?)\]\]", MAIN.read_text("utf-8"), re.S).group(1)
        vehicle = LuaRuntime()
        vehicle.execute("""
            now, sent = 0, 0
            os.clockhp = function() return now end
            obj = {getId = function() return 7 end, queueGameEngineLua = function() sent = sent + 1 end}
            hydros = {enableVirtualWheel = function(_, angle, force) angleFn, forceFn = angle, force end}
            function step(torque, n) for _ = 1, n do now = now + 0.005; angleFn(); forceFn(nil, 0, torque) end end
        """)
        vehicle.execute(f"electrics = {{values = {{steering_input = {steering}}}}} v = {{data = {{input = {{steeringWheelLock = {lock}}}}}}}")
        vehicle.execute(code)
        vehicle.execute("step(0, 20)")
        return vehicle

    def test_a_pull_weaker_than_friction_leaves_the_wheel_where_it_is(self):
        vehicle = self.car(steering=0.4)
        vehicle.execute("rcpWheel.free = true step(0.06, 200)")
        self.assertAlmostEqual(0.4, vehicle.eval("rcpWheel.angle"), 6)

    def test_torque_turns_it_against_its_sign_up_to_the_lock(self):
        vehicle = self.car(steering=0.4)
        vehicle.execute("rcpWheel.free = true step(1, 20)")
        self.assertLess(vehicle.eval("rcpWheel.angle"), 0.4)
        vehicle.execute("step(1, 2000)")
        self.assertEqual(-1, vehicle.eval("rcpWheel.angle"))

    def test_a_quick_rack_comes_back_in_fewer_turns(self):
        angles = []
        for lock in (270, 900):
            vehicle = self.car(lock)
            vehicle.execute("rcpWheel.free = true step(-0.3, 20)")
            angles.append(vehicle.eval("rcpWheel.angle"))
        self.assertAlmostEqual(900 / 270, angles[0] / angles[1], 3)

    def test_it_keeps_the_hands_speed_and_runs_out(self):
        vehicle = self.car()
        # 0.01 of the lock every 5 ms: about 900 degrees a second.
        vehicle.execute("for _ = 1, 40 do electrics.values.steering_input = electrics.values.steering_input + 0.01 step(0, 1) end")
        vehicle.execute("rcpWheel.free = true")
        left = vehicle.eval("rcpWheel.angle")
        vehicle.execute("step(0, 10)")
        self.assertGreater(vehicle.eval("rcpWheel.angle"), left + 0.05)
        vehicle.execute("step(0, 2000)")
        self.assertEqual(0, vehicle.eval("rcpWheel.vel"))

    def test_a_wheel_held_still_is_let_go_still(self):
        vehicle = self.car(steering=0.5)
        self.assertLess(abs(vehicle.eval("rcpWheel.vel")), 0.2)

    def test_the_phone_hears_about_it_sixty_times_a_second(self):
        vehicle = self.car()
        vehicle.execute("rcpWheel.free = true sent = 0 step(0, 200)")
        self.assertTrue(45 <= vehicle.eval("sent") <= 65, vehicle.eval("sent"))


class DoorsTest(unittest.TestCase):
    def test_doors_open_on_the_phones_own_car(self):
        game = Game()
        first, second = game.car(7, 0), game.car(8, 1)
        game.connect(A)
        game.connect(B, b"Second")
        game.send(ip=B, buttons=DOORS_OPEN)
        self.assertEqual(0, len(game.queued(first, b"action:latchesOpen")))
        self.assertEqual(1, len(game.queued(second, b"action:latchesOpen")))


class SharedLayoutTest(unittest.TestCase):
    """The app and the mod must agree on every button number."""

    def test_every_button_of_the_app_exists_on_the_virtual_device(self):
        bits = [int(b) for b in re.findall(r"const val BUTTON_\w+ = 1 shl (\d+)", PROTOCOL_KT.read_text("utf-8"))]
        count = int(re.search(r"local N_BUTTONS = (\d+)", MAIN.read_text("utf-8")).group(1))
        self.assertEqual(sorted(set(bits)), list(range(count)))

    def test_no_control_is_bound_twice(self):
        bindings = json.loads((MOD / "settings/inputmaps/bngremotectrlprov2.json").read_text("utf-8"))["bindings"]
        controls = [b["control"] for b in bindings]
        self.assertEqual(len(controls), len(set(controls)))


if __name__ == "__main__":
    unittest.main()
