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
ENGINE = MOD / "lua/vehicle/extensions/remotecontrolpro/engine.lua"
DAMAGE = MOD / "lua/vehicle/extensions/remotecontrolpro/damage.lua"
TELEMETRY = MOD / "lua/vehicle/extensions/remotecontrolpro/telemetry.lua"
DAMAGE_KT = ROOT / "Android/Udpsteering/app/src/main/java/com/beamng/remotecontrol/protocol/Damage.kt"
PROTOCOL_KT = ROOT / "Android/Udpsteering/app/src/main/java/com/beamng/remotecontrol/protocol/ModProtocol.kt"

CRUISE, DOORS_OPEN, HORN = 1 << 26, 1 << 16, 1 << 2
A, B = "192.168.1.10", "192.168.1.11"


def control(steering=0.0, throttle=0.0, brake=0.0, clutch=0.0, handbrake=0.0, buttons=0, look=(0.0, 0.0), menu=0):
    return struct.pack("<3sB5fI2fI", b"RCP", 1, steering, throttle, brake, clutch, handbrake, buttons, *look, menu)


class Game:
    def __init__(self):
        self.lua = LuaRuntime(encoding=None)
        self.lua.execute((Path(__file__).parent / "fake_game.lua").read_bytes())
        self.lua.eval(b"function(p) package.path = p end")((MOD / "lua/?.lua").as_posix().encode())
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


class SilentPhoneTest(unittest.TestCase):
    """The connection drops in the middle of driving."""

    def drive(self):
        game = Game()
        game.connect()
        game.send(steering=0.5, throttle=1.0, brake=0.5, clutch=0.25, handbrake=1.0, buttons=HORN)
        return game

    def axes(self, game):
        return [game.emitted(b"axis", axis)[-1][1] for axis in range(5)]

    def test_gas_and_brake_are_released_soon_the_rest_stays(self):
        game = self.drive()
        game.frame(ms=750)
        self.assertEqual([0.75, 0, 0, 0.25, 1.0], self.axes(game))
        self.assertEqual([(b"down", 1)], game.emitted(b"button", 2))

    def test_a_short_gap_changes_nothing(self):
        game = self.drive()
        for _ in range(6):
            game.frame(ms=100)
        self.assertEqual(1.0, self.axes(game)[1])

    def test_the_next_packet_brings_them_back(self):
        game = self.drive()
        game.frame(ms=2000)
        game.send(steering=0.5, throttle=1.0, brake=0.5, clutch=0.25, handbrake=1.0, buttons=HORN)
        self.assertEqual([0.75, 1.0, 0.5, 0.25, 1.0], self.axes(game))
        self.assertEqual([(b"down", 1)], game.emitted(b"button", 2))

    def test_a_hello_alone_does_not_hold_the_gas(self):
        game = self.drive()
        game.packet(b"RCP?|1|Phone")
        game.frame(ms=1000)
        self.assertEqual(0, self.axes(game)[1])

    def test_a_game_that_stood_still_finds_the_packets_first(self):
        game = self.drive()
        before = len(game.emitted(b"axis", 1))
        game.packet(control(steering=0.5, throttle=1.0, brake=0.5, clutch=0.25, handbrake=1.0, buttons=HORN))
        game.frame(ms=4000)
        self.assertEqual(before, len(game.emitted(b"axis", 1)))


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
            extensions = {cruiseControl = cc, use = function() return cc end, isExtensionLoaded = function() return true end, load = function() end}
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


class DamageTest(unittest.TestCase):
    """The damage report: main.lua passes it on, damage.lua makes it from the game's damageTracker."""

    def test_it_reaches_only_the_phone_of_that_car_and_is_repeated(self):
        game = Game()
        game.car(7, 0), game.car(8, 1)
        game.connect(A)
        game.connect(B, b"Second")
        game.mod[b"onDamage"](8, b"900000|FL1|tank")
        self.assertEqual([], game.sent(b"RCPD", A))
        self.assertEqual([b"RCPD|900000|FL1|tank"], game.sent(b"RCPD", B))
        for _ in range(40):
            game.frame()
        self.assertGreater(len(game.sent(b"RCPD", B)), 1)
        self.assertEqual([], game.sent(b"RCPD", A))

    def test_a_car_that_left_takes_its_report_with_it(self):
        game = Game()
        game.car(7, 0)
        game.connect()
        game.mod[b"onDamage"](7, b"000000||tank")
        game.mod[b"onVehicleDestroyed"](7)
        before = len(game.sent(b"RCPD"))
        for _ in range(40):
            game.frame()
        self.assertEqual(before, len(game.sent(b"RCPD")))

    def car(self):
        lua = LuaRuntime()
        lua.execute("""
            data, sentReports = {}, {}
            function set(g, n, x) data[g] = data[g] or {} data[g][n] = x end
            damageTracker = {getDamage = function(g, n) return data[g] and data[g][n] or false end}
            v = {data = {wheels = {[0] = {name = 'FL', node1 = 1, node2 = 2}, {name = 'FR', node1 = 1, node2 = 2}, {name = 'disc', node1 = 1, node2 = 2, hasTire = false}}}}
            devices = {mainEngine = {deviceCategories = {engine = true}}, gearbox = {deviceCategories = {gearbox = true}},
              wheelaxleFL = {deviceCategories = {shaft = true}}, driveshaft = {deviceCategories = {shaft = true}}}
            powertrain = {getDevices = function() return devices end}
            energyStorage = {getStorages = function() return {mainTank = {type = 'fuelTank'}, n2o = {type = 'n2oTank'}} end}
            obj = {getId = function() return 7 end, queueGameEngineLua = function(_, s) sentReports[#sentReports + 1] = s end}
        """)
        lua.globals()["D"] = lua.execute(DAMAGE.read_text("utf-8"))
        return lua

    def report(self, lua):
        return lua.eval("D.report()")

    def test_a_whole_car(self):
        self.assertEqual("000000|FL0,FR0|", self.report(self.car()))

    def test_body_and_wheels(self):
        lua = self.car()
        lua.execute("set('body','FL',0.1) set('body','FR',0.004) set('body','MR',0.012) set('body','RR',3) set('body','RL',0/0)")
        lua.execute("set('wheels','tireFL',true) set('wheels','brakeOverHeatFL',0.6) set('wheels','brakeOverHeatFR',0)")
        self.assertEqual("500109|FL9,FR0|", self.report(lua))
        lua.execute("set('wheels','FR',true) set('wheels','brakeFR',true) set('wheels','tireFR',true)")
        self.assertEqual("500109|FL9,FR2|", self.report(lua))

    def test_a_dead_engine_is_listed_once(self):
        lua = self.car()
        lua.execute("set('engine','engineReducedTorque',true) set('engine','impactDamage',true)")
        self.assertEqual("weak", self.report(lua).split("|")[2])
        lua.execute("set('powertrain','mainEngine',true) set('engine','engineDisabled',true)")
        self.assertEqual("engine", self.report(lua).split("|")[2])
        lua.execute("set('engine','engineLockedUp',true)")
        self.assertEqual("locked", self.report(lua).split("|")[2])

    def test_a_wheel_takes_its_shaft_with_it(self):
        lua = self.car()
        lua.execute("set('powertrain','wheelaxleFL',true)")
        self.assertEqual("drivetrain", self.report(lua).split("|")[2])
        lua.execute("set('wheels','FL',true)")
        self.assertEqual("", self.report(lua).split("|")[2])

    def test_changes_are_told_once_and_a_repair_at_once(self):
        lua = self.car()
        lua.execute("function run(s) for _ = 1, s * 50 do D.updateGFX(0.02) end end run(2)")
        self.assertEqual(1, lua.eval("#sentReports"))
        lua.execute("set('energyStorage','mainTank',true) set('energyStorage','n2o',true) set('engine','starvedOfOil',true) run(1)")
        self.assertIn("|oillow,tank", lua.eval("sentReports[2]"))
        lua.execute("set('engine','starvedOfOil',false) run(2)")
        self.assertEqual(2, lua.eval("#sentReports"))
        lua.execute("run(4)")
        self.assertEqual(3, lua.eval("#sentReports"))
        lua.execute("set('engine','coolantOverheating',true) run(1) data = {} D.onReset() D.updateGFX(0.02)")
        self.assertIn('"000000|FL0,FR0|"', lua.eval("sentReports[#sentReports]"))

    def test_the_app_knows_every_word(self):
        words = set(re.findall(r"add\('(\w+)'\)", DAMAGE.read_text("utf-8")))
        words |= set(re.findall(r"^  \{'(\w+)',", DAMAGE.read_text("utf-8"), re.M))
        self.assertEqual(words, set(re.findall(r'^    [A-Z_]+\("(\w+)"', DAMAGE_KT.read_text("utf-8"), re.M)))


class EngineTest(unittest.TestCase):
    """The start/stop button: the mod's side, then the car's side against the game's ignition rules."""

    START, STOP, IGNITION = 1 << 27, 1 << 28, 1 << 29
    NONE, OFF, ON, CRANKING, RUNNING, STALLED, BROKEN = range(7)

    def test_each_phone_starts_its_own_car_once(self):
        game = Game()
        first, second = game.car(7, 0), game.car(8, 1)
        game.connect(A)
        game.connect(B, b"Second")
        for _ in range(5):
            game.send(ip=B, buttons=self.START)
        self.assertEqual(0, len(game.queued(first, b"remotecontrolpro_engine.start()")))
        self.assertEqual(1, len(game.queued(second, b"remotecontrolpro_engine.start()")))
        game.send(ip=B, buttons=self.STOP)
        game.send(ip=B, buttons=self.IGNITION)
        self.assertEqual(1, len(game.queued(second, b"remotecontrolpro_engine.stop()")))
        self.assertEqual(1, len(game.queued(second, b"remotecontrolpro_engine.ignition()")))

    def test_it_never_reaches_the_virtual_device(self):
        game = Game()
        game.car(7, 0)
        game.connect()
        game.send(buttons=self.START | self.STOP | self.IGNITION)
        self.assertEqual([], [e for e in game.g[b"emitted"].values() if e[b"kind"] == b"button"])

    def test_a_forbidden_ignition_is_respected(self):
        for action in (b"activateStarterMotor", b"setIgnitionLevel3"):
            game = Game()
            car = game.car(7, 0)
            game.connect()
            game.g[b"blocked"][action] = True
            game.send(buttons=self.START)
            self.assertEqual(0, len(game.queued(car, b"remotecontrolpro_engine.start()")))

    def test_a_change_asks_the_car_for_its_data_at_once(self):
        game = Game()
        car = game.car(7, 0)
        game.connect()
        before = len(game.queued(car, b"onVehicleInfo"))
        game.mod[b"onEngineState"](7)
        game.mod[b"onEngineState"](99)  # gone since
        self.assertEqual(before + 1, len(game.queued(car, b"onVehicleInfo")))

    def car(self, engine="{starterEngagedCoef = 0}", levels="nil", level=0):
        lua = LuaRuntime()
        lua.execute(f"""
            reports = 0
            engine = {engine}
            v = {{data = {{electrics = {{allowedIgnitionLevels = {levels}}}}}}}
            powertrain = {{getDevicesByCategory = function() return {{engine}} end}}
            electrics = {{values = {{ignitionLevel = {level}, engineRunning = 0}}}}
            electrics.setIgnitionLevel = function(n)
                electrics.values.ignitionLevel = n
                if engine and engine.starterEngagedCoef then engine.starterEngagedCoef = n == 3 and 1 or 0 end
                if n < 2 then electrics.values.engineRunning = 0 end
            end
            obj = {{getId = function() return 7 end, queueGameEngineLua = function() reports = reports + 1 end}}
            function fire() electrics.values.engineRunning = 1 electrics.setIgnitionLevel(2) end
        """)
        lua.globals()["E"] = lua.execute(ENGINE.read_text("utf-8"))
        lua.execute("function run(s) for _ = 1, s * 50 do E.updateGFX(0.02) end end run(0.2)")
        return lua

    def state(self, lua):
        lua.execute("run(0.2)")
        return lua.eval("E.features()") // 16 % 8

    def test_from_off_to_running_and_back(self):
        lua = self.car()
        self.assertEqual(self.OFF, self.state(lua))
        lua.execute("E.start()")
        self.assertEqual(self.CRANKING, self.state(lua))
        lua.execute("fire()")
        self.assertEqual(self.RUNNING, self.state(lua))
        lua.execute("E.start()")
        self.assertEqual(2, lua.eval("electrics.values.ignitionLevel"))
        lua.execute("E.stop()")
        self.assertEqual(self.OFF, self.state(lua))

    def test_a_starter_that_gets_nowhere_is_let_go(self):
        lua = self.car()
        lua.execute("E.start() run(7)")
        self.assertEqual(self.CRANKING, self.state(lua))
        lua.execute("run(2)")
        self.assertEqual(self.ON, self.state(lua))

    def test_somebody_elses_starter_is_left_alone(self):
        lua = self.car()
        lua.execute("electrics.setIgnitionLevel(3) run(20)")
        self.assertEqual(self.CRANKING, self.state(lua))

    def test_stalled_is_an_engine_that_ran(self):
        lua = self.car()
        lua.execute("E.ignition()")
        self.assertEqual(self.ON, self.state(lua))
        lua.execute("fire()")
        self.state(lua)
        lua.execute("electrics.values.engineRunning = 0")
        self.assertEqual(self.STALLED, self.state(lua))
        lua.execute("E.stop()")
        self.state(lua)
        lua.execute("E.ignition()")
        self.assertEqual(self.ON, self.state(lua))

    def test_a_broken_engine_does_not_turn(self):
        lua = self.car("{starterEngagedCoef = 0, isDisabled = true}")
        lua.execute("E.start()")
        self.assertEqual(self.BROKEN, self.state(lua))
        self.assertEqual(0, lua.eval("electrics.values.ignitionLevel"))

    def test_an_electric_car_is_ready_with_the_ignition(self):
        lua = self.car("{}")
        self.assertEqual(self.OFF, self.state(lua))
        lua.execute("E.start()")
        self.assertEqual(2, lua.eval("electrics.values.ignitionLevel"))
        self.assertEqual(self.RUNNING, self.state(lua))
        self.assertEqual(self.RUNNING * 16 + 128, lua.eval("E.features()"))

    def test_the_highest_gear_is_reported_at_once(self):
        lua = self.car()
        def top():
            lua.execute("run(0.2)")
            return lua.eval("E.features()") // 256
        self.assertEqual(0, top())
        lua.execute("electrics.values.maxGearIndex = 6 electrics.values.gearIndex = 5")
        self.assertEqual(0, top())
        before = lua.eval("reports")
        lua.execute("electrics.values.gearIndex = 6")
        self.assertEqual(1, top())
        self.assertEqual(before + 1, lua.eval("reports"))
        lua.execute("electrics.values.maxGearIndex = 0 electrics.values.gearIndex = 0")
        self.assertEqual(0, top())

    def test_trailers_and_cars_without_an_engine_have_no_button(self):
        self.assertEqual(self.NONE, self.state(self.car(levels="{0}")))
        self.assertEqual(self.NONE, self.state(self.car(engine="nil")))

    def test_only_changes_are_reported(self):
        lua = self.car()
        lua.execute("run(5)")
        self.assertEqual(1, lua.eval("reports"))
        lua.execute("E.start() run(1)")
        self.assertEqual(2, lua.eval("reports"))

    def test_the_app_numbers_the_states_and_commands_the_same(self):
        kotlin = PROTOCOL_KT.read_text("utf-8")
        body = re.search(r"enum class EngineState \{(.*?)\n    \}", kotlin, re.S).group(1)
        names = re.findall(r"\b[A-Z]{3,}\b", re.sub(r"/\*\*.*?\*/", "", body, flags=re.S))
        order = re.search(r"local ([A-Z, ]+) = 0, 1, 2, 3, 4, 5, 6", ENGINE.read_text("utf-8")).group(1)
        self.assertEqual(order.split(", "), names)
        self.assertEqual({"START": 27, "STOP": 28, "IGNITION": 29}, {n: int(b) for n, b in re.findall(r"const val ENGINE_(\w+) = 1 shl (\d+)", kotlin)})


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


class SteeringOwnerTest(unittest.TestCase):
    """While the virtual wheel is on, the game ignores the keyboard and every other wheel."""

    def test_a_phone_that_only_shows_gauges_leaves_the_steering_alone(self):
        game = Game()
        car = game.car(7, 0)
        game.connect()
        for _ in range(50):
            game.send()
        self.assertEqual([], game.queued(car, b"enableVirtualWheel(true"))

    def test_a_new_drive_screen_gives_the_steering_back(self):
        game = Game()
        car = game.car(7, 0)
        game.connect()
        game.send(buttons=1 << 31)
        self.assertEqual(1, len(game.queued(car, b"enableVirtualWheel(true")))
        for _ in range(5):
            game.packet(control(), port=5001)
            game.frame()
        self.assertEqual(1, len(game.queued(car, b"enableVirtualWheel(false")))
        self.assertEqual(1, len(game.queued(car, b"enableVirtualWheel(true")))
        game.packet(control(buttons=1 << 31), port=5001)
        game.frame()
        self.assertEqual(2, len(game.queued(car, b"enableVirtualWheel(true")))


class DoorsTest(unittest.TestCase):
    def test_doors_open_on_the_phones_own_car(self):
        game = Game()
        first, second = game.car(7, 0), game.car(8, 1)
        game.connect(A)
        game.connect(B, b"Second")
        game.send(ip=B, buttons=DOORS_OPEN)
        self.assertEqual(0, len(game.queued(first, b"action:latchesOpen")))
        self.assertEqual(1, len(game.queued(second, b"action:latchesOpen")))


class CarPictureTest(unittest.TestCase):
    PNG = bytes(range(256)) * 9  # 2304 bytes: three pieces

    def game(self, picture=True):
        game = Game()
        game.pictures = game.lua.eval(b"require('ge/extensions/remotecontrolpro/carpicture')")
        game.lua.execute(b"PIC = nil require('ge/extensions/remotecontrolpro/carpicture').get = function() return PIC end")
        game.vehicle = game.car(7, 0)
        if picture:
            self.picture(game, 300)
        return game

    def picture(self, game, number):
        game.lua.eval(b"""function(id, png) PIC = {id = id, data = png, chunks = 3, funcs = {'lowbeam', 'signal_L'},
            wheelIds = {0, 1}, info = 'RCPI|' .. id .. '|2304|480|1,2;3,4|0,1,2,ffffff,1'} end""")(number, self.PNG)

    def hello(self, game, wants=b"|1"):
        game.packet(b"RCP?|1|Phone|100" + wants)
        game.frame()

    def seconds(self, game, seconds):
        for _ in range(round(seconds * 10)):
            game.frame(100)

    def test_only_a_phone_that_shows_the_car_gets_it(self):
        for wants in (b"", b"|0"):
            game = self.game()
            self.hello(game, wants)
            self.seconds(game, 2)
            self.assertEqual([], game.sent(b"RCPI"))
            self.assertEqual([], game.queued(game.vehicle, b"startCar"))

    def test_the_offer_is_repeated_until_the_phone_has_it(self):
        game = self.game()
        self.hello(game)
        self.seconds(game, 2)
        self.assertGreaterEqual(len(game.sent(b"RCPI|300|")), 3)
        game.packet(b"RCPG|300|-1|0")
        game.frame()
        offers = len(game.sent(b"RCPI"))
        self.seconds(game, 2)
        self.assertEqual(offers, len(game.sent(b"RCPI")))
        self.picture(game, 301)
        game.frame()
        self.assertEqual(1, len(game.sent(b"RCPI|301|")))

    def test_pieces_make_up_the_picture(self):
        game = self.game()
        self.hello(game)
        game.packet(b"RCPG|300|0|32")
        game.frame()
        pieces = game.sent(b"RCPB")
        self.assertEqual([(300, 0), (300, 1), (300, 2)], [struct.unpack("<IH", p[4:10]) for p in pieces])
        self.assertEqual(self.PNG, b"".join(p[10:] for p in pieces))

    def test_requests_that_make_no_sense_send_nothing(self):
        game = self.game()
        game.packet(b"RCPG|300|0|32")  # before any hello
        self.hello(game)
        for junk in (b"RCPG|299|0|32", b"RCPG|300|3|32", b"RCPG|300|0|0", b"RCPG|300|x|1", b"RCPG|300|0|32|1", b"RCPG|"):
            game.packet(junk)
        game.packet(b"RCPG|300|0|32", ip=B)
        game.frame()
        self.assertEqual([], game.sent(b"RCPB") + game.sent(b"RCPB", ip=B))

    def test_no_picture_is_said_so_the_phone_draws_its_own_car(self):
        game = self.game(picture=False)
        self.hello(game)
        self.seconds(game, 1)
        self.assertIn(b"RCPI|0", game.sent(b"RCPI"))
        self.picture(game, 300)
        game.frame()
        self.assertEqual(1, len(game.sent(b"RCPI|300|")))
        game.lua.execute(b"PIC = nil")
        game.frame()
        self.assertEqual(b"RCPI|0", game.sent(b"RCPI")[-1])

    def test_another_dashboard_stops_the_car_sending(self):
        game = self.game()
        self.hello(game)
        self.assertEqual(1, len(game.queued(game.vehicle, b"startCar(\"192.168.1.10\", 5000, 300, {\"lowbeam\",\"signal_L\"}, {0,1})")))
        self.hello(game, b"")
        self.assertIn(b"stopCar", game.vehicle[b"queued"][len(game.vehicle[b"queued"])])

    def test_a_new_drive_screen_gets_the_picture_again(self):
        game = self.game()
        self.hello(game)
        game.packet(b"RCPG|300|-1|0")
        game.frame()
        before = len(game.sent(b"RCPI|300|"))
        game.packet(b"RCP?|1|Phone|100|1", port=5001)
        self.seconds(game, 1)
        self.assertGreater(len(game.sent(b"RCPI|300|")), before)

    def test_back_to_a_car_after_one_without_a_picture(self):
        game = self.game()
        self.hello(game)
        game.packet(b"RCPG|300|-1|0")
        game.frame()
        before = len(game.sent(b"RCPI|300|"))
        game.lua.execute(b"OLD = PIC PIC = nil")
        game.frame()
        game.lua.execute(b"PIC = OLD")
        game.frame()
        self.assertEqual(before + 1, len(game.sent(b"RCPI|300|")))

    def test_when_a_picture_is_taken(self):
        game = Game()
        car = game.car(7, 0)
        game.connect()
        module = game.lua.eval(b"require('ge/extensions/remotecontrolpro/carpicture')")
        jobs = lambda: game.g[b"jobs"] or 0
        module[b"changed"](7, 1000)
        module[b"get"](car, 2000)
        self.assertEqual(0, jobs())  # its textures still load
        module[b"get"](car, 6000)
        module[b"get"](car, 20000)
        self.assertEqual(1, jobs())  # one at a time


class CarLiveTest(unittest.TestCase):
    """The car's side: lamps and tyres as the phone reads them."""

    def car(self):
        lua = LuaRuntime(encoding=None)
        lua.execute(b"""
            sent, clock, closed = {}, 0, 0
            socket = {udp = function() return {sendto = function(_, d, ip, port) sent[#sent + 1] = d end, close = function() closed = closed + 1 end} end}
            HighPerfTimer = function() return {reset = function() end, stop = function() return clock end} end
            electrics = {values = {}}
            wheels = {wheelRotators = {}}
            function wheel(id, slip, ground, load) wheels.wheelRotators[id] = {hasTire = true, lastSlip = slip, downForceRaw = load or 3000, contactMaterialID1 = 4, contactMaterialID2 = ground} end
            log = function() end
        """)
        lua.globals()[b"T"] = lua.execute(TELEMETRY.read_bytes())
        lua.execute(b"T.startCar('1.2.3.4', 5, 300, {'low', 'left', 'gone', 'on'}, {0, 1, 2, 3})")
        return lua

    def line(self, lua, ms=100):
        lua.execute(b"clock = clock + %d T.updateGFX(0.016)" % ms)
        return lua.eval(b"sent[#sent]").split(b"|")

    def test_lamps(self):
        lua = self.car()
        lua.execute(b"electrics.values = {low = 1, left = 0.02, on = true}")
        self.assertEqual([b"RCPL", b"300", b"9109", b"0000"], self.line(lua))
        lua.execute(b"electrics.values = {low = 0/0, left = -3, on = false, gone = 1e30}")
        self.assertEqual(b"0090", self.line(lua)[2])

    def test_tyres(self):
        lua = self.car()
        lua.execute(b"wheel(0, 2, 10) wheel(1, 40, 10) wheel(2, 40, 15) wheel(3, 40, 10, 0)")
        self.assertEqual(b"09j0", self.line(lua)[3])  # driving, sliding, sliding on earth, in the air
        lua.execute(b"wheel(0, 0/0, 10) wheel(1, 3, 10)")
        self.assertRegex(self.line(lua)[3], b"^0[1-3]j0$")

    def test_two_phones_on_one_car_both_hear_it(self):
        lua = self.car()
        lua.execute(b"T.startCar('1.2.3.5', 5, 300, {'low'}, {0}) sent = {}")
        self.line(lua)
        self.assertEqual(2, lua.eval(b"#sent"))
        lua.execute(b"T.stopCar('1.2.3.4') sent = {}")
        self.line(lua, 1000)
        self.assertEqual([b"RCPL|300|0|0"], list(lua.eval(b"sent").values()))

    def test_it_sends_no_more_than_needed_and_stops(self):
        lua = self.car()
        lua.execute(b"for i = 1, 100 do clock = clock + 10 T.updateGFX(0.01) end")
        self.assertTrue(3 <= lua.eval(b"#sent") <= 6, lua.eval(b"#sent"))
        lua.execute(b"n = 0 for i = 1, 100 do clock = clock + 10 electrics.values.low = i % 2 T.updateGFX(0.01) end")
        self.assertLessEqual(lua.eval(b"#sent"), 40)
        lua.execute(b"T.stopCar() count = #sent clock = clock + 1000 T.updateGFX(0.01)")
        self.assertEqual(lua.eval(b"count"), lua.eval(b"#sent"))
        self.assertEqual(1, lua.eval(b"closed"))


class GaugeStreamTest(unittest.TestCase):
    """OutGauge and MotionSim to every phone that drives the car: one may steer, another be the pedals."""

    def setUp(self):
        self.lua = LuaRuntime(encoding=None)
        self.lua.execute(b"""
            sent, clock, closed = {}, 0, 0
            socket = {udp = function() return {
                sendto = function(_, d, ip, port) sent[#sent + 1] = ip .. ':' .. port .. ':' .. #d end, close = function() closed = closed + 1 end} end}
            HighPerfTimer = function() return {reset = function() end, stop = function() return clock end} end
            electrics = {values = {watertemp = 90}}
            settings = {getValue = function() end}
            newExponentialSmoothingT = function() return {get = function(_, v) return v end} end
            sensors = {ffiSensors = {sensorX = 0, sensorY = 0, sensorZ = 0}}
            local function zeros() return 0, 0, 0 end
            obj = {getPositionXYZ = zeros, getVelocityXYZ = zeros, getRollPitchYaw = zeros, getRollPitchYawAngularVelocity = zeros,
                getDirectionVectorUp = function() return {x = 0, y = 0, z = 1} end}
            package.preload['protocols/outgauge'] = function() return {getStructDefinition = function() return 'float rpm;' end, fillStruct = function() end} end
            package.preload['protocols/motionSim'] = function() return {getStructDefinition = function()
                local s = 'char format[4];'
                for _, k in ipairs({'pos', 'vel', 'acc', 'up'}) do s = s .. ('float kX, kY, kZ;'):gsub('k', k) end
                for _, k in ipairs({'Pos', 'Vel', 'Acc'}) do s = s .. ('float rollk, pitchk, yawk;'):gsub('k', k) end
                return s
            end} end
            log = function() end
        """)
        self.lua.globals()[b"T"] = self.lua.execute(TELEMETRY.read_bytes())

    def tick(self, before=b""):
        self.lua.execute(before + b" sent = {} clock = clock + 100 T.updateGFX(0.016)")
        return sorted(self.lua.eval(b"sent").values())

    def test_both_phones_of_a_car_get_everything_however_often_it_is_asked_for(self):
        start = b"T.start('a', 1, 2, true, true) T.start('b', 1, 2, true, true)"
        for _ in range(3):
            self.assertEqual([b"a:1:4", b"a:2:88", b"b:1:4", b"b:2:88"], self.tick(start))
        self.assertEqual(0, self.lua.eval(b"closed"))

    def test_one_phone_leaving_or_served_by_the_game_leaves_the_other_alone(self):
        self.tick(b"T.start('a', 1, 2, true, true) T.start('b', 1, 2, true, false)")
        self.assertEqual([b"b:1:4"], self.tick(b"T.start('a', 1, 2, false, false)"))
        self.assertEqual([b"b:1:4"], self.tick(b"T.stop('a')"))
        self.assertEqual([], self.tick(b"T.stop('b')"))
        self.assertEqual(1, self.lua.eval(b"closed"))


class RouteTest(unittest.TestCase):
    """Directions: a town of straight roads, north is +y, the car at the origin facing north."""

    def game(self, wants=b"1", roads=b""):
        game = Game()
        game.vehicle = game.car(7, 0)
        game.packet(b"RCP?|1|Phone|100|0|" + wants)
        game.lua.execute(roads or b"""
            G.road('a', 0, 0) G.road('b', 0, 200, 'a') G.road('c', 0, 400, 'b') G.road('d', 100, 200, 'b')
            G.road('e', 100, 400, 'd') G.road('f', 200, 200, 'd') G.road('g', 100, 900, 'e')""")
        return game

    def frames(self, game, n=20):
        for _ in range(n):
            game.frame()

    def go(self, game, *names):
        game.lua.execute(b"G.sent = {} G.goTo(" + b",".join(b"'%s'" % n for n in names) + b")")
        self.frames(game)
        return game.sent(b"RCPN")

    def test_the_next_two_turns_and_the_way_left(self):
        self.assertEqual(b"RCPN|1000|90|200|-90|300|0", self.go(self.game(), b"a", b"b", b"d", b"e", b"g")[-1])

    def test_a_bend_without_a_junction_and_a_junction_straight_ahead_are_no_turns(self):
        self.assertEqual(b"RCPN|400|0|0|0|0|0", self.go(self.game(), b"a", b"b", b"c")[-1])
        bend = b"G.road('a', 0, 0) G.road('b', 0, 100, 'a') G.road('c', 100, 100, 'b')"
        self.assertEqual(b"RCPN|200|0|0|0|0|0", self.go(self.game(roads=bend), b"a", b"b", b"c")[-1])

    def test_a_fork_is_told_although_it_hardly_bends(self):
        fork = b"G.road('a', 0, 0) G.road('b', 0, 100, 'a') G.road('c', 0, 200, 'b') G.road('d', 30, 200, 'b')"
        self.assertEqual(b"RCPN|204|30|100|0|0|0", self.go(self.game(roads=fork), b"a", b"b", b"d")[-1])

    def test_a_rounded_corner_is_one_turn(self):
        corner = b"""G.road('a', 0, 0) G.road('b', 0, 100, 'a') G.road('c', 4, 106, 'b') G.road('d', 100, 106, 'c')
            G.road('x', 0, 200, 'b') G.road('y', -50, 106, 'c')"""
        turn = self.go(self.game(roads=corner), b"a", b"b", b"c", b"d")[-1].split(b"|")
        self.assertTrue(60 <= int(turn[2]) <= 90, turn)
        self.assertEqual(b"0", turn[4])

    def test_nothing_without_a_route_or_a_phone_that_asks(self):
        game = self.game()
        self.frames(game)
        self.assertEqual([b"RCPN|off"], game.sent(b"RCPN"))
        self.assertEqual([], self.go(self.game(wants=b"0"), b"a", b"b"))
        old = Game()
        old.car(7, 0)
        old.connect()
        old.lua.execute(b"G.road('a', 0, 0) G.road('b', 0, 200, 'a')")
        self.assertEqual([], self.go(old, b"a", b"b"))

    def test_only_the_first_player_has_a_route(self):
        game = self.game()
        game.frame()
        game.lua.execute(b"G.players['vinput0'] = 1")
        self.assertEqual([], self.go(game, b"a", b"b"))

    def test_the_wrong_way_is_told_after_a_while_and_not_when_backing_up(self):
        game = self.game()
        game.lua.execute(b"local v = G.vehicles[7] v.vel.y = -10")
        self.assertTrue(self.go(game, b"a", b"b")[-1].endswith(b"|0"))
        self.frames(game, 150)
        self.assertTrue(game.sent(b"RCPN")[-1].endswith(b"|0"))
        game.lua.execute(b"G.vehicles[7].dir.y = -1")
        self.frames(game, 30)
        self.assertTrue(game.sent(b"RCPN")[-1].endswith(b"|0"))
        self.frames(game, 120)
        self.assertTrue(game.sent(b"RCPN")[-1].endswith(b"|1"))

    def test_arriving(self):
        game = self.game()
        self.go(game, b"a", b"b")
        game.lua.execute(b"core_groundMarkers.routePlanner.path = {} remotecontrolpro_main.onReachedTargetPos()")
        self.frames(game)
        self.assertEqual(b"RCPN|arrived", game.sent(b"RCPN")[-1])
        self.frames(game, 220)
        self.assertEqual(b"RCPN|off", game.sent(b"RCPN")[-1])

    def test_the_road_ahead_is_sent_only_while_it_is_looked_at(self):
        game = self.game()
        self.go(game, b"a", b"b", b"d", b"e")
        self.assertEqual([], game.sent(b"RCPR") + game.sent(b"RCPM"))
        game = self.game(wants=b"2")
        self.go(game, b"a", b"b", b"d", b"e", b"g")
        kind, x, y, way, roads = game.sent(b"RCPR")[-1].split(b"|")
        self.assertEqual((b"0", b"0", b"0,0;0,2000;1000,2000;1000,4000"), (x, y, way))
        self.assertEqual([b"0,2000;0,4000", b"1000,2000;2000,2000"], sorted(roads.split(b"/")))
        self.assertEqual(b"RCPM|0.00|0.00|0.000|1.000", game.sent(b"RCPM")[-1])

    def test_a_dense_town_still_fits_one_datagram(self):
        grid = b"for x = 0, 30 do for y = 0, 30 do G.road(x .. '_' .. y, x * 20, y * 20) end end " \
               b"for x = 0, 30 do for y = 0, 30 do for _, n in ipairs({(x + 1) .. '_' .. y, x .. '_' .. (y + 1)}) do " \
               b"if G.nodes[n] then G.graph[x .. '_' .. y][n] = {} G.graph[n][x .. '_' .. y] = {} end end end end"
        game = self.game(wants=b"2", roads=grid)
        self.go(game, *[b"0_%d" % i for i in range(31)])
        self.assertLessEqual(max(map(len, game.sent(b"RCPR"))), 1300)

    def test_the_road_behind_stays_until_the_game_finds_another_way(self):
        lua = LuaRuntime(encoding=None)
        lua.globals()[b"R"] = lua.execute((MOD / "lua/ge/extensions/remotecontrolpro/route.lua").read_bytes())
        lua.execute(b"""
            local function way(...) local p = {} for i, n in ipairs({...}) do p[i] = {wp = n, pos = {x = 0, y = n * 10}} end return p end
            local t = R.newTrail()
            t(way(1, 2, 3), 0, 5)
            passed = #t(way(2, 3), 0, 12)
            for i = 3, 9 do most = #t(way(i, i + 1), 0, i * 10 - 5) end
            left = #t(way(50, 51), 0, 495)""")
        self.assertEqual((1, 3, 0), tuple(lua.globals()[k] for k in (b"passed", b"most", b"left")))


class LapsTest(unittest.TestCase):
    """Lap times out of the game's race object (gameplay/race/race.lua)."""

    def game(self, wants=b"1"):
        game = Game()
        game.car(7, 0)
        game.packet(b"RCP?|1|Phone|100|0|0|" + wants)
        game.lua.execute(b"""
            -- lap(number, start, checkpoint times ..): a finished lap as the game keeps it.
            function segments(start, ...)
                local out, from = {}, start
                for i, t in ipairs({...}) do out[i] = {segment = i, beginTime = from, endTime = t, duration = t - from} from = t end
                return out, from
            end
            function lap(n, start, ...)
                local times, finish = segments(start, ...)
                return {lap = n - 1, beginTime = start, endTime = finish, duration = finish - start, segmentTimes = times}
            end
            state = {active = true, complete = false, currentLap = 0, startTime = 0, endTime = 0, currentTimes = {}, historicTimes = {}}
            race = {started = true, time = 0, lapCount = 5, states = {[7] = state}}
            function hook(name) remotecontrolpro_main[name]({race = race, time = race.time}) end
        """)
        return game

    def after(self, game, lua=b"", dt=0.016):
        """What the phone hears after [lua], in the game's clock."""
        game.lua.execute(b"G.sent = {} " + lua)
        game.g[b"now"] = game.g[b"now"] + 120
        game.mod[b"onUpdate"](0.016, dt)
        said = game.sent(b"RCPT")
        return said[-1] if said else None

    def test_first_lap(self):
        game = self.game()
        self.assertEqual(b"RCPT|off", self.after(game))
        self.assertIsNone(self.after(game))
        self.assertEqual(b"RCPT|r|1|5|31400||31400||0|1|", self.after(game, b"hook('onRaceStarted') race.time = 31.4"))

    def test_ahead_and_behind_at_a_checkpoint(self):
        game = self.game()
        start = b"state.historicTimes = {lap(1, 0, 30, 60, 90), lap(2, 90, 118, 148, 175)} state.currentLap = 2 race.time = 205 "
        self.assertEqual(b"RCPT|r|3|5|30000||205000|85000|2|1|90000,85000", self.after(game, start + b"hook('onRacePathnodeReached')"))
        self.assertEqual(b"-420", self.after(game, b"state.currentTimes = segments(175, 202.58)").split(b"|")[5])
        self.assertEqual(b"610", self.after(game, b"state.currentTimes = segments(175, 202.58, 233.61)").split(b"|")[5])

    def test_a_lap_with_skipped_checkpoints_is_not_the_best(self):
        game = self.game()
        said = self.after(game, b"state.historicTimes = {lap(1, 0, 30, 60, 90), lap(2, 90, 100)} state.currentLap = 2 race.time = 101 hook('onRaceStarted')")
        self.assertEqual([b"90000", b"1"], said.split(b"|")[7:9])

    def test_the_result_stays_ten_seconds_even_if_the_race_is_gone_at_once(self):
        game = self.game()
        self.after(game, b"hook('onRaceStarted') race.time = 10")
        over = b"state.historicTimes = {lap(1, 0, 90)} state.complete = true state.active = false state.endTime = 90 hook('onRaceComplete') race.started = false"
        self.assertEqual(b"RCPT|f|1|5|0||90000|90000|1|1|90000", self.after(game, over))
        game.g[b"now"] = game.g[b"now"] + 9000
        self.assertTrue(self.after(game).startswith(b"RCPT|f"))
        game.g[b"now"] = game.g[b"now"] + 1000
        game.packet(b"RCP?|1|Phone|100|0|0|1")
        self.assertEqual(b"RCPT|off", self.after(game))

    def test_a_race_that_was_stopped_aborted_or_dropped_is_over(self):
        for end in (b"race.started = false", b"state.active = false hook('onRaceAborted')", b"remotecontrolpro_main.onAnyMissionChanged('stopped')"):
            game = self.game()
            self.after(game, b"hook('onRaceStarted') race.time = 10")
            self.assertEqual(b"RCPT|off", self.after(game, end), end)

    def test_a_still_clock_ends_it_but_a_pause_does_not(self):
        game = self.game()
        self.after(game, b"hook('onRaceStarted') race.time = 10")
        self.after(game)
        self.assertTrue(self.after(game, dt=0).startswith(b"RCPT|r"))
        self.assertTrue(self.after(game, b"race.suspended = true", dt=5).startswith(b"RCPT|r"))
        self.assertEqual(b"RCPT|off", self.after(game, b"race.suspended = false", dt=5))

    def test_hotlapping_has_no_end_and_others_races_are_not_told(self):
        game = self.game()
        self.assertEqual(b"0", self.after(game, b"race.lapCount = 1000 race.time = 1 hook('onRaceStarted')").split(b"|")[3])
        game = self.game()
        self.assertEqual(b"RCPT|off", self.after(game, b"race.states = {[8] = state} hook('onRaceStarted')"))
        self.assertIsNone(self.after(self.game(b"0"), b"hook('onRaceStarted')"))

    def test_forty_laps_fit_one_datagram(self):
        said = self.after(self.game(), b"for i = 1, 300 do state.historicTimes[i] = lap(i, i * 5000, i * 5000 + 4000) end race.time = 1600000 hook('onRaceStarted')")
        self.assertEqual(b"261", said.split(b"|")[9])
        self.assertLess(len(said), 1300)


class BrakesTest(unittest.TestCase):
    """Brake temperatures, with the pads of the game's lua/vehicle/wheels.lua."""

    PADS = {"basic": (0.018462, -0.013846, 3, 7, -0.988), "full-race": (0.009231, -0.0115, 0.8, 12.5, -0.988),
            "carbon-ceramic": (0.016, -0.011, -0.8, 16, -0.996)}

    def setUp(self):
        self.lua = LuaRuntime(encoding=None)
        self.lua.execute(b"""
            sent = {}
            socket = {udp = function() return {sendto = function(_, d, ip, port) sent[#sent + 1] = ip .. ':' .. port .. ':' .. d end, close = function() end} end}
            v = {data = {wheels = {}}}
            wheels = {wheelRotators = {}}
            log = function() end
        """)
        self.lua.globals()[b"T"] = self.lua.execute(TELEMETRY.read_bytes())

    def wheel(self, i, name, temp, pad="basic", extra=b""):
        a, b, c, d, e = self.PADS[pad]
        grip = min(1, max(0, 1 / (1 + math.exp(-(a * temp + c))) + 1 / (1 + math.exp(-(b * temp + d))) + e))
        self.lua.execute(f"""v.data.wheels[{i}] = {{name = '{name}', node1 = 1, node2 = 2}}
            wheels.wheelRotators[{i}] = {{enableBrakeThermals = true, brakeSurfaceTemperature = {temp}, brakeThermalEfficiency = {grip},
                thermalEfficiencyConfig = {{w1x1Coef = {a}, w2x1Coef = {b}, b1 = {c}, b2 = {d}, a = {e}}}}}
            local w = wheels.wheelRotators[{i}] """.encode() + extra)

    def states(self, pad, *temps):
        out = []
        for t in temps:
            self.wheel(0, "FL", t, pad)
            out.append(self.lua.eval(b"T.brakeMessage()").decode().split(",")[1])
        return "".join(out)

    def test_the_state_follows_the_pad_and_not_the_temperature(self):
        self.assertEqual("nnwhx", self.states("basic", 20, 150, 280, 350, 420))
        self.assertEqual("cnnx", self.states("full-race", 20, 400, 600, 1000))
        self.assertEqual("cnnx", self.states("carbon-ceramic", 20, 400, 800, 1400))

    def test_every_wheel_in_order(self):
        self.wheel(0, "FL", 412.4, extra=b"w.isBrakeMolten = true")
        self.wheel(1, "FR", 20, extra=b"w.isBroken = true")
        self.wheel(2, "RL", 20, extra=b"w.padGlazingFactor = 1 w.brakeThermalEfficiency = w.brakeThermalEfficiency * 0.8")
        self.wheel(3, "RR", 20, extra=b"w.enableBrakeThermals = false")
        self.assertEqual(b"RCPK|FL,m,412;FR,-,0;RL,n,20;RR,-,0", self.lua.eval(b"T.brakeMessage()"))
        self.lua.execute(b"wheels.wheelRotators[0].brakeSurfaceTemperature = 0/0")
        self.assertTrue(self.lua.eval(b"T.brakeMessage()").startswith(b"RCPK|FL,-,0;"))

    def test_four_times_a_second_to_every_phone_until_it_stops(self):
        self.wheel(0, "FL", 20)
        self.lua.execute(b"T.startBrakes('a', 1) T.startBrakes('a', 1) T.startBrakes('b', 2) for i = 1, 65 do T.updateGFX(0.016) end")
        self.assertEqual(8, self.lua.eval(b"#sent"))
        self.assertEqual(b"a:1:RCPK|FL,n,20", sorted(self.lua.eval(b"sent").values())[0])
        self.lua.execute(b"T.stopBrakes() sent = {} for i = 1, 65 do T.updateGFX(0.016) end")
        self.assertEqual(0, self.lua.eval(b"#sent"))

    def test_only_for_a_phone_that_asks(self):
        game = Game()
        car = game.car(7, 0)
        game.connect()
        game.frame()
        self.assertEqual([], game.queued(car, b"Brakes(\"192.168.1.10\", "))
        game.packet(b"RCP?|1|Phone|100|0|0|0|1")
        for _ in range(3):
            game.frame()
        self.assertEqual(1, len(game.queued(car, b"startBrakes")))
        game.packet(b"RCP?|1|Phone|100")
        game.frame()
        self.assertEqual(1, len([c for c in game.queued(car, b"stopBrakes") if b"stopCar" not in c]))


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
