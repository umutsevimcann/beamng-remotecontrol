-- RemoteControlPro: the route the player set in the game, for the phone's directions.
-- Author: umutsevimcann. License: ISC.
--
-- The game (core_groundMarkers) keeps the way to the target as a list of points with the
-- distance left, but says nothing about turns. They are found here by the rule the game's
-- own floating arrows follow (core/groundMarkerArrows.lua): a junction where the way bends
-- by more than 25 degrees, or where another road goes straighter ahead.

local M = {}

local min, max, abs, floor = math.min, math.max, math.abs, math.floor
local atan2, deg, sqrt = math.atan2, math.deg, math.sqrt

local BEND = 25         -- degrees, the game's own limit
local FORK = 30         -- what a fork without a real bend is reported as
local ARM = 12          -- metres before and after a junction that give the direction of a turn
local TOGETHER = 25     -- junctions this close are one turn: the lanes of a divided road
local LOOK_AHEAD = 5000 -- metres; the phone says "straight on" long before that
local SHAPE_AHEAD = 400 -- metres of road that are drawn
local SIDE_LENGTH = 90  -- metres of every road that branches off
local MAX_POINTS = 70
local MAX_SIDES = 24
local MAX_BYTES = 1300  -- one datagram, below what Wi-Fi would split

-- Degrees from one direction to the other, positive to the right (x is east, y is north).
local function bend(ax, ay, bx, by)
  return -deg(atan2(ax * by - ay * bx, ax * bx + ay * by))
end
M.bend = bend

-- The point [dist] metres from path[i] along the way, forwards (step 1) or back (-1).
local function along(path, i, dist, step)
  local a = path[i].pos
  while path[i + step] do
    local b = path[i + step].pos
    local dx, dy = b.x - a.x, b.y - a.y
    local d = sqrt(dx * dx + dy * dy)
    if d >= dist then return a.x + dx * dist / d, a.y + dy * dist / d end
    dist = dist - d
    i, a = i + step, b
  end
  return a.x, a.y
end

-- How the way bends at path[i], or nil when nobody would call it a turn.
-- [links](wp) = positions of the neighbours of a node, by node.
local function turnAt(path, i, links)
  local node = path[i]
  if not node.wp or (node.linkCount or 0) <= 2 then return nil end
  local p, before, after = node.pos, path[i - 1].pos, path[i + 1].pos
  local ax, ay = p.x - before.x, p.y - before.y
  local bx, by = after.x - p.x, after.y - p.y
  if ax * ax + ay * ay < 0.01 or bx * bx + by * by < 0.01 then return nil end
  local here = bend(ax, ay, bx, by)
  -- Corners are often rounded off with several nodes: over a longer way the turn is all there.
  local x0, y0 = along(path, i, ARM, -1)
  local x1, y1 = along(path, i, ARM, 1)
  local wide = bend(p.x - x0, p.y - y0, x1 - p.x, y1 - p.y)
  if abs(here) > BEND then
    return (wide * here > 0 and abs(wide) > abs(here)) and wide or here
  end
  for wp, pos in pairs(links(node.wp)) do
    if wp ~= path[i - 1].wp and wp ~= path[i + 1].wp then
      local other = bend(ax, ay, pos.x - p.x, pos.y - p.y)
      if abs(other) < abs(here) then return here > other and FORK or -FORK end
    end
  end
  return nil
end

-- The next two turns: {angle, dist}, dist in metres from the car.
function M.turns(path, links)
  local found = {}
  local total = path[1] and path[1].distToTarget or 0
  for i = 2, #path - 1 do
    local dist = total - (path[i].distToTarget or 0)
    local last = found[#found]
    if dist > LOOK_AHEAD or (#found == 2 and dist > last.dist + TOGETHER) then break end
    local angle = turnAt(path, i, links)
    if angle then
      if last and dist - last.dist < TOGETHER and last.angle * angle > 0 then
        if abs(angle) > abs(last.angle) then last.angle = angle end
      elseif #found < 2 then
        found[#found + 1] = {angle = angle, dist = dist}
      else
        break
      end
    end
  end
  return found
end

local function round(v) return floor(v + 0.5) end

-- "RCPN|<metres left>|<angle>|<metres>|<angle after it>|<metres>|<wrong way>"
function M.info(path, links, wrongWay)
  local total = path[1] and path[1].distToTarget
  if not path[2] or not total or total ~= total or total == math.huge then return nil end
  local turns = M.turns(path, links)
  local a, b = turns[1] or {angle = 0, dist = 0}, turns[2] or {angle = 0, dist = 0}
  return string.format('RCPN|%d|%d|%d|%d|%d|%d', round(total), round(a.angle), round(a.dist), round(b.angle), round(b.dist), wrongWay and 1 or 0)
end

-- One road that branches off [from] over the node [wp], up to SIDE_LENGTH or its next junction.
local function side(from, wp, pos, links, seen)
  local points, length = {from, pos}, 0
  local last, a = nil, from
  while true do
    seen[wp] = true
    length = length + sqrt((pos.x - a.x) ^ 2 + (pos.y - a.y) ^ 2)
    if length >= SIDE_LENGTH or #points >= 8 then break end
    local nextWp, nextPos, count = nil, nil, 0
    for n, p in pairs(links(wp)) do
      if not seen[n] and n ~= last then nextWp, nextPos, count = n, p, count + 1 end
    end
    if count ~= 1 then break end
    last, a, wp, pos = wp, pos, nextWp, nextPos
    points[#points + 1] = pos
  end
  return points
end

-- "RCPR|<x>|<y>|<way>|<other roads>": points "x,y;x,y..", decimetres from (x, y) metres,
-- roads apart by "/". [behind] = nodes the car has passed, oldest first: {wp, pos}.
function M.shape(path, links, behind)
  if not path[2] then return nil end
  local ox, oy = round(path[1].pos.x), round(path[1].pos.y)
  local function text(points)
    local out = {}
    for i, p in ipairs(points) do out[i] = string.format('%d,%d', round((p.x - ox) * 10), round((p.y - oy) * 10)) end
    return table.concat(out, ';')
  end
  local total = path[1].distToTarget or 0
  local nodes, way, seen = {}, {}, {}
  for _, n in ipairs(behind) do
    nodes[#nodes + 1] = n
    way[#way + 1] = n.pos
  end
  for i, n in ipairs(path) do
    if n.wp then nodes[#nodes + 1] = n end
    way[#way + 1] = n.pos
    if total - (n.distToTarget or 0) > SHAPE_AHEAD or #way >= MAX_POINTS then break end
  end
  for _, n in ipairs(nodes) do seen[n.wp] = true end
  local message = string.format('RCPR|%d|%d|%s|', ox, oy, text(way))
  local sides = 0
  for _, n in ipairs(nodes) do
    for wp, pos in pairs(links(n.wp)) do
      -- The way itself goes on beyond the last node: its neighbour is not a side road.
      if not seen[wp] and n ~= nodes[#nodes] then
        local road = text(side(n.pos, wp, pos, links, seen))
        if sides >= MAX_SIDES or #message + #road + 1 > MAX_BYTES then return message end
        message = message .. (sides > 0 and '/' or '') .. road
        sides = sides + 1
      end
    end
  end
  return message
end

-- Keeps the last nodes the car has passed, so that the road does not end under it.
function M.newTrail()
  local behind, first = {}, nil
  return function(path, x, y)
    local now
    for _, n in ipairs(path) do
      if n.wp then
        now = n
        break
      end
    end
    if first and now and first.wp ~= now.wp then
      local still = false
      for i = 1, min(#path, 12) do still = still or path[i].wp == first.wp end
      -- Farther away it was not passed: the game has found another way.
      if not still and (first.pos.x - x) ^ 2 + (first.pos.y - y) ^ 2 < 40 ^ 2 then
        behind[#behind + 1] = first
        if #behind > 3 then table.remove(behind, 1) end
      else
        behind = {}
      end
    end
    first = now and {wp = now.wp, pos = now.pos} or nil
    return behind
  end
end

return M
