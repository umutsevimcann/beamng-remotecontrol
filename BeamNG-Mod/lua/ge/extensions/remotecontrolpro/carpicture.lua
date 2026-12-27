-- RemoteControlPro: the picture of a car from above, for the phone's Drift dashboard.
-- Author: umutsevimcann. License: ISC.
--
-- The game renders the car alone, on a transparent background, through a render view of
-- its own (the same tools as lua/ge/extensions/render/renderViews.lua). So every car a
-- player picks has a picture, mods included, with its own paint and parts, and nothing of
-- the game's artwork is shipped with the mod or the app.
--
-- Next to the picture goes a layout: where each wheel and each lamp of the car is, read
-- from the car itself. The phone draws light, smoke and rubber there.
--
-- Not an extension: main.lua loads it with require and calls it.

local M = {}

local logTag = 'remotecontrolpro'
-- 512: at 1024 pixels a black blotch appeared on the right of every car (0.41).
local SIZE = 512
local FILE = 'temp/remotecontrolpro_car.png'
local CAMERA_HEIGHT = 60       -- metres; from far away the sides of the car do not show
local MARGIN = 1.06            -- picture side / longer side of the car
local SETTLE_FRAMES = 6
local SETTLE_SECONDS = 0.1
local TRIES = 3
-- Brightness (0..255, the 80th percentile of the brightest channel) that shows a car well.
local BRIGHT, BRIGHT_LOW, BRIGHT_HIGH = 180, 135, 220
local MAX_BYTES = 600 * 1024
local QUIET_MS = 1500          -- a car that has just appeared still loads its textures
local RETRY_MS = 5000          -- the shortest time between two pictures of one car
local MAX_FAILS = 3            -- then the phone keeps its drawn car until this one changes
local MAX_LAMPS, MAX_WHEELS, MAX_FUNCS = 48, 12, 40

M.CHUNK = 1024

local cars = {}                -- vehicle id -> {dirtyAt, takenAt, picture, damage}
local busy = false
local exposure = 4             -- where the last picture came out well
local nextId = os.time() % 1000000000

local min, max, floor, abs = math.min, math.max, math.floor, math.abs

local function carOf(vehId)
  local car = cars[vehId]
  if not car then
    car = {dirtyAt = 0, takenAt = -math.huge, failed = 0}
    cars[vehId] = car
  end
  return car
end

-- ==================== layout ====================

local function cm(v) return floor(v * 100 + 0.5) end

local function channel(v) return min(255, max(0, floor(tonumber(v) or 0))) end

-- Wheels and lamps in centimetres from the middle of the picture: x to the right, y to
-- the front. A lamp also names the electrics value that lights it (as an index of funcs).
local function layoutOf(vehicle, centre, right, front)
  local wheels, lamps, funcs, wheelIds = {}, {}, {}, {}
  local data = core_vehicle_manager.getVehicleData(vehicle:getID())
  local vdata = data and data.vdata
  if not vdata then return wheels, lamps, funcs, wheelIds end
  local origin = vehicle:getPosition()
  local function place(p)
    local q = p + origin - centre
    return cm(q:dot(right)), cm(q:dot(front))
  end

  for i = 0, 63 do
    local w = vdata.wheels and vdata.wheels[i]
    -- Some cars model a brake disc as a wheel without a tyre.
    if w and w.node1 and w.node2 and w.hasTire ~= false and #wheels < MAX_WHEELS then
      local x, y = place((vec3(vehicle:getNodePosition(w.node1)) + vec3(vehicle:getNodePosition(w.node2))) * 0.5)
      wheels[#wheels + 1] = x .. ',' .. y
      wheelIds[#wheelIds + 1] = i
    end
  end

  local funcIndex, seen = {}, {}
  for i = 0, 511 do
    local p = vdata.props and vdata.props[i]
    if not p then break end
    -- Below a metre of reach it is a number plate or gauge light.
    if (p.mesh == 'SPOTLIGHT' or p.mesh == 'POINTLIGHT') and p.pid and type(p.func) == 'string'
      and p.func:match('^[%w_]+$') and (tonumber(p.lightRange) or 10) >= 1 and #lamps < MAX_LAMPS then
      local prop = vehicle:getProp(p.pid)
      if prop then
        local world = prop:getLiveTransformWorld()
        local x, y = place(vec3(world:getColumn(3)))
        local aim = (quat(world:toQuatF()) * vec3(0, 1, 0)):dot(front)
        local color = p.lightColor or {}
        local rgb = string.format('%02x%02x%02x', channel(color.r), channel(color.g), channel(color.b))
        -- Lamps of one kind a hand's width apart are one spot of light from above.
        local key = p.func .. rgb .. floor(x / 20) .. '/' .. floor(y / 20)
        if not seen[key] and (funcIndex[p.func] or #funcs < MAX_FUNCS) then
          seen[key] = true
          if not funcIndex[p.func] then
            funcs[#funcs + 1] = p.func
            funcIndex[p.func] = #funcs - 1
          end
          local beam = (p.mesh == 'SPOTLIGHT' and aim > 0.8 and (tonumber(p.lightRange) or 0) >= 40) and 1 or 0
          lamps[#lamps + 1] = string.format('%d,%d,%d,%s,%d', funcIndex[p.func], x, y, rgb, beam)
        end
      end
    end
  end
  return wheels, lamps, funcs, wheelIds
end

-- ==================== picture ====================

local function brightnessOf(bitmap)
  local color = ColorI(0, 0, 0, 0)
  local values = {}
  for y = 8, SIZE - 1, 16 do
    for x = 8, SIZE - 1, 16 do
      bitmap:getColor(x, y, color)
      if color.alpha > 200 then values[#values + 1] = max(color.red, color.green, color.blue) end
    end
  end
  if #values < 8 then return nil end
  table.sort(values)
  return values[floor(#values * 0.8)]
end

-- The game's screen-space shadows are worked out for the main view only. Our view reads the
-- mask left over from there, and the trees on the player's screen end up on the bonnet.
-- One frame without them is enough; [frame] draws it.
local function withoutScreenShadows(frame)
  local name = '$AL::UseSSSmask'
  local was = VariableRegistry.get(name)
  if not was then return frame() end
  VariableRegistry.set(name, false)
  local ok, err = pcall(frame)
  VariableRegistry.set(name, was)
  if not ok then error(err, 0) end
end

local function take(job, vehicle)
  local view = RenderViewManagerInstance:getOrCreateView('remotecontrolproCar')
  view.luaOwned = true
  local ok, result = pcall(function()
    local box = vehicle:getSpawnWorldOOBB()
    local half = box:getHalfExtents()
    local side = max(half.x, half.y) * 2 * MARGIN
    if not (side > 0.3 and side < 60) then return nil end
    local fov = math.deg(2 * math.atan(side / 2 / CAMERA_HEIGHT))
    view.renderCubemap = false
    view.resolution = Point2I(SIZE, SIZE)
    view.viewPort = RectI(0, 0, SIZE, SIZE)
    view.namedTexTargetColor = 'remotecontrolproCar'
    view.usePostEffects = false -- they fill the transparent background
    view.renderEditorIcons = false
    view.clearColor = ColorI(0, 0, 0, 0)
    view:enterFocusObjectsMode()
    view:addFocusObject(vehicle)
    view.fov = fov
    view.frustum = Frustum.construct(false, math.rad(fov), 1, CAMERA_HEIGHT - 20, CAMERA_HEIGHT + 20)
    view.useManualEV = false

    local centre, front, right
    -- Every frame: the car may be moving. Along the car's own up, so a slope does not tilt it.
    local function aim()
      centre = vec3(vehicle:getSpawnWorldOOBB():getCenter())
      front = vec3(vehicle:getDirectionVector())
      local up = vec3(vehicle:getDirectionVectorUp())
      right = front:cross(up)
      local rot = quatFromDir(-up, front)
      local matrix = QuatF(rot.x, rot.y, rot.z, rot.w):getMatrix()
      matrix:setPosition(centre + up * CAMERA_HEIGHT)
      view.cameraMatrix = matrix
    end

    local best
    for try = 1, TRIES do
      view.currentExposure = exposure
      local started, frames = os.clockhp(), 0
      while frames < SETTLE_FRAMES or os.clockhp() - started < SETTLE_SECONDS do
        aim()
        job.yield()
        frames = frames + 1
        if not getObjectByID(vehicle:getID()) then return nil end
      end
      withoutScreenShadows(function()
        aim()
        job.yield()
      end)
      if not getObjectByID(vehicle:getID()) then return nil end
      FS:removeFile(FILE)
      if not view:saveToDisk(FILE) then return nil end
      local bitmap = GBitmap()
      if not bitmap:loadFile(FILE) then return nil end
      local bright = brightnessOf(bitmap)
      if not bright then return nil end
      local off = abs(bright - BRIGHT)
      if not best or off < best.off then best = {off = off, data = readFile(FILE), exposure = exposure} end
      if bright >= BRIGHT_LOW and bright <= BRIGHT_HIGH then break end
      -- The picture holds linear light, but only the sun's share follows the exposure, hence the
      -- power; a clipped pixel hides how far off it really is.
      local factor = bright >= 250 and 0.35 or (BRIGHT / max(bright, 20)) ^ 2.2
      exposure = min(5000, max(0.01, exposure * min(8, max(0.2, factor))))
      job.yield()
    end
    exposure = best.exposure
    if not best.data or #best.data > MAX_BYTES or best.data:sub(2, 4) ~= 'PNG' then return nil end

    aim()
    local wheels, lamps, funcs, wheelIds = layoutOf(vehicle, centre, right, front)
    nextId = nextId + 1
    return {
      id = nextId, data = best.data, chunks = math.ceil(#best.data / M.CHUNK), funcs = funcs, wheelIds = wheelIds,
      info = string.format('RCPI|%d|%d|%d|%s|%s', nextId, #best.data, cm(side), table.concat(wheels, ';'), table.concat(lamps, ';')),
    }
  end)
  RenderViewManagerInstance:destroyView(view)
  FS:removeFile(FILE)
  if not ok then
    log('W', logTag, 'no picture of the car: ' .. tostring(result))
    return nil
  end
  return result
end

-- ==================== for main.lua ====================

-- The car looks different: new, repainted, other parts.
function M.changed(vehId, now)
  local car = carOf(vehId)
  car.dirtyAt = now
  car.dirty = true
  car.failed = 0
end

function M.forget(vehId)
  cars[vehId] = nil
end

-- [damage] as the car reports it. A crash is worth a new picture once the car stands
-- still, a repair as well.
function M.damage(vehId, damage, speed, now)
  local car = cars[vehId]
  if not car or damage ~= damage then return end
  car.lastDamage = damage
  if car.picture and not car.dirty and speed < 1 and abs(damage - (car.damage or 0)) > max(300, (car.damage or 0) * 0.1) then
    M.changed(vehId, now)
  end
end

-- The latest picture of [vehicle], or nil; takes one when it is due. Called while a phone wants it.
function M.get(vehicle, now)
  local vehId = vehicle:getId()
  local car = carOf(vehId)
  local due = car.dirty or (not car.picture and car.failed < MAX_FAILS)
  if due and not busy and now - car.dirtyAt >= QUIET_MS and now - car.takenAt >= RETRY_MS then
    busy = true
    car.dirty = false
    car.takenAt = now
    car.damage = car.lastDamage or 0
    core_jobsystem.create(function(job)
      local picture = take(job, vehicle)
      car.picture = picture -- nil: the phone goes back to its drawn car
      car.failed = picture and 0 or car.failed + 1
      busy = false
    end, 0) -- 0: every yield waits for the next frame, the default of 10 ms does not
  end
  return car.picture
end

-- "RCPB", uint32 id, uint16 index (little-endian), then up to CHUNK bytes of the PNG.
function M.chunk(picture, index)
  if index < 0 or index >= picture.chunks then return nil end
  local id = picture.id
  return 'RCPB' .. string.char(id % 256, floor(id / 256) % 256, floor(id / 65536) % 256, floor(id / 16777216) % 256,
    index % 256, floor(index / 256)) .. picture.data:sub(index * M.CHUNK + 1, (index + 1) * M.CHUNK)
end

return M
