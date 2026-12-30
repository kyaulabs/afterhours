"""Pose and sample the rigid Blender joints. Frame zero of each clip is its server tell."""
import json
import struct
import bpy
from mathutils import Matrix, Quaternion, Vector
from math import atan2, exp, pi, radians, sin, sqrt
from wyrm_model import WING_KNUCKLE, WING_TIP
from creature_bake import write_creature
import stone_hunts

WYRM_CRYSTAL_FACETS = {'wyrm_amethyst', 'wyrm_facet', 'wyrm_crystal_core', 'wyrm_crystal_blue', 'wyrm_crystal_bleb'}
WYRM_DISPLAY_INTERVALS = 120
WYRM_INTERVALS = 40
EVERCOIL_INTERVALS = 32
COIL_FOLD = (((27, 9, 4), 15), ((27, 10, 11), 8),
             ((23, 20, 4), 13), ((25, 9, 3), 8))
# Left and right tips curl along separate paths beneath the mantle.
COIL_TIP_CURL = (((-30, -30, -23, -21, 21), 20, .20),
                 ((-30, -6, -15, -29, -7), 26, .20),
                 ((8, -39, -23, -18, -4), 17, .177),
                 ((-45, -19, -31, -24, 32), 11, .288),
                 ((-18, -46, -39, 15, 5), -20, .246),
                 ((-26, -26, -23, 11, -15), -8, .15),
                 ((-42, -58, -3, -5, -3), 20, .293),
                 ((-30, -38, -11, 7, 5), 12, .245))
# Each arm leaves the mantle in its own lane during the downstroke.
COIL_THRUST_LANES = ((.46, 1.22, 2.88), (1.13, .61, 2.79),
                     (1.26, -.22, 2.70), (.83, -.99, 2.62))
# Blender forward is +Y. These clips follow the original hunt clips in the export.
COIL_SWIMS = {'swim_forward': (0, 1), 'swim_reverse': (0, -1),
              'swim_left': (1, 0), 'swim_right': (-1, 0)}

def ease(t,a,b):
    x=max(0,min(1,(t-a)/(b-a)))
    return x*x*(3-2*x)

def pulse(t,a,b,c,d):
    return ease(t,a,b)*(1-ease(t,c,d))


def chain_direction(points, i):
    center = points[i]
    before = center - points[i - 1] if i else points[1] - center
    after = points[i + 1] - center if i + 1 < len(points) else before
    return (before.normalized() + after.normalized()).normalized()


def gather_coil_arm(bones, rest, pair, side, axis, tuck):
    """Draw the joints inward under the mantle while keeping each section's thickness."""
    name = f'arm{pair}_{side}'
    turn, pitch, pull = COIL_TIP_CURL[2 * pair + (side > 0)]
    tip_tuck = tuck ** 3
    rotation = Quaternion()
    original = Vector()
    parent = Vector()
    for i in range(8):
        key = name + str(i)
        bone = bones[key]
        original += rotation @ rest[key]
        radius = original.xy.length
        # Pull the outer spans farther than the roots buried in the mantle.
        contraction = .5 * tuck + pull * tip_tuck * ease(i, 2, 7)
        scale = 1 - contraction * radius / (1.6 + radius)
        joint = Vector((original.x * scale, original.y * scale, original.z))
        inverse = rotation.inverted()
        bone.location = inverse @ (joint - parent)
        parent = joint
        next_rotation = rotation @ bone.rotation_euler.to_quaternion()
        if i >= 3:
            bend = i - 3
            # Turn in the mantle's horizontal plane, even after the shoulder has rolled down.
            inward = Quaternion((0, 0, 1), radians(side * turn[bend] * tip_tuck))
            slope = Quaternion(axis, radians(pitch * (.55, .30, .15, 0, 0)[bend] * tip_tuck))
            next_rotation = inward @ next_rotation @ slope
            bone.rotation_euler = (inverse @ next_rotation).to_euler()
        rotation = next_rotation


def extend_coil_arm(bones, rest, name, pair, side, thrust):
    """Align the whole arm, including its hooked tip, along the downward stroke."""
    chain = [bones[name + str(i)] for i in range(11)]
    rest_path, pose, length = [], [], [0]
    rest_center, center, rotation = Vector(), Vector(), Quaternion()
    for i, bone in enumerate(chain):
        offset = rest[name + str(i)]
        rest_center += offset
        rest_path.append(rest_center.copy())
        if i:
            length.append(length[-1] + offset.length)
        center += rotation @ bone.location
        rotation = rotation @ bone.rotation_euler.to_quaternion()
        pose.append((center.copy(), rotation))

    x, y, drop = COIL_THRUST_LANES[pair]
    stroke = []
    for distance in length:
        fraction = distance / length[-1]
        lane = .74 + .26 * ease(fraction, 0, .14) - .04 * fraction
        stroke.append(Vector((side * x * lane, y * lane, .96 - drop * fraction)))

    posed_path = [center for center, _ in pose]
    extension = [center.lerp(target, thrust) for center, target in zip(posed_path, stroke)]
    path_weight = .10 if pair == 3 else .32
    parent, parent_rotation = Vector(), Quaternion()
    for i, bone in enumerate(chain):
        _, original = pose[i]
        rest_axis = chain_direction(rest_path, i)
        target_axis = chain_direction(stroke, i)
        target = (original @ rest_axis).rotation_difference(target_axis) @ original
        direction = chain_direction(extension, i)
        rotation = chain_direction(posed_path, i).rotation_difference(direction) @ original
        correction = (rotation @ rest_axis).rotation_difference(direction)
        path_aligned = Quaternion().slerp(correction, thrust) @ rotation
        aligned = original.slerp(target, thrust).slerp(path_aligned, path_weight)
        joint = extension[i]
        inverse = parent_rotation.inverted()
        bone.location = inverse @ (joint - parent)
        bone.rotation_euler = (inverse @ aligned).to_euler()
        parent, parent_rotation = joint, aligned


def swim_coil_arm(bones, name, travel, wind, stroke):
    """Sweep back from the direction of travel while leaving the eight roots spread."""
    chain = [bones[name + str(i)] for i in range(11)]
    points, rotations, swept = [], [], []
    center, rotation = Vector(), Quaternion()
    for bone in chain:
        center += rotation @ bone.location
        rotation = rotation @ bone.rotation_euler.to_quaternion()
        radius = center.xy.length
        influence = 1 - exp(-max(0, radius - .72) / 3.2)
        offset = travel * (wind * .60 - stroke * 1.85) * influence
        reach = 1 - .07 * stroke * influence
        points.append(center.copy())
        rotations.append(rotation)
        swept.append(Vector((center.x * reach, center.y * reach, center.z - .26 * stroke * influence)) + offset)

    parent, parent_rotation = Vector(), Quaternion()
    for i, bone in enumerate(chain):
        joint = swept[i]
        align = chain_direction(points, i).rotation_difference(chain_direction(swept, i))
        rotation = align @ rotations[i]
        inverse = parent_rotation.inverted()
        bone.location = inverse @ (joint - parent)
        bone.rotation_euler = (inverse @ rotation).to_euler()
        parent, parent_rotation = joint, rotation


def wyrm_climb_root(t):
    """Forward distance and elevation in model units from the top of the lip."""
    forward = -2.04 + 1.62 * ease(t, .10, .64) + 2.92 * ease(t, .50, .98)
    height = -1.86 + 1.86 * ease(t, .12, .70)
    return Vector((0, forward, height))


def wyrm_paw(bones, rest, name, target, angle=0, braced=0):
    """Solve the native upper/lower joints and an independently leveled paw."""
    upper, lower, paw = (bones[name + part] for part in ('0', '1', 'paw'))
    body = bones['body']
    body_rotation = body.rotation_euler.to_quaternion()
    section = bones['chest' if name.startswith('leg0') else 'hips']
    section_origin = body.location + body_rotation @ section.location
    section_rotation = body_rotation @ section.rotation_euler.to_quaternion()
    section_inverse = section_rotation.inverted()
    target = section_inverse @ (target - section_origin)
    shoulder = rest[name + '0'].copy()
    upper_axis, lower_axis = rest[name + '1'], rest[name + 'paw']
    upper_length, lower_length = upper_axis.length, lower_axis.length
    direction = (target - shoulder).normalized()
    distance = (target - shoulder).length
    # The shoulder blade can slide forward a little as the limb bears weight.
    adjustment = max(0, distance - upper_length - lower_length + .015)
    shoulder += direction * adjustment
    distance -= adjustment
    elbow = upper_axis - direction * upper_axis.dot(direction)
    if braced:
        fold = section_inverse @ Vector((.30 * (1 if shoulder.x > 0 else -1), -.70, .90))
        fold -= direction * fold.dot(direction)
        elbow = elbow.normalized().lerp(fold.normalized(), braced)
    if elbow.length < .02:
        elbow = direction.cross(Vector((1, 0, 0)))
    projection = (upper_length ** 2 - lower_length ** 2 + distance ** 2) / (2 * distance)
    knee = shoulder + direction * projection + elbow.normalized() * sqrt(max(0, upper_length ** 2 - projection ** 2))
    upper_rotation = upper_axis.rotation_difference(knee - shoulder)
    lower_rotation = (upper_rotation @ lower_axis).rotation_difference(target - knee) @ upper_rotation
    upper.location = shoulder
    upper.rotation_euler = upper_rotation.to_euler()
    lower.rotation_euler = (upper_rotation.inverted() @ lower_rotation).to_euler()
    paw_rotation = Quaternion((1, 0, 0), radians(angle))
    paw.rotation_euler = (lower_rotation.inverted() @ section_inverse @ paw_rotation).to_euler()


def wyrm_step(point, destination, t, start, finish, lift):
    swing = ease(t, start, finish)
    return point.lerp(destination, swing) + Vector((0, 0, lift * sin(pi * swing)))


def place_wyrm_paws(bones, rest, turn, move, t, rear=0):
    for pair in (0, 1):
        for side in (-1, 1):
            name = f'leg{pair}_{side}'
            section = rest['chest' if pair == 0 else 'hips']
            neutral = sum((rest[name + part] for part in ('0', '1', 'paw')), section.copy())
            target = neutral.copy()
            angle = 0
            if move == 'walk':
                phase = (t + .25 + .50 * ((pair == 0) == (side < 0))) % 1
                target.y -= .49 * sin(2 * pi * phase)
                target.z += .29 * pulse(phase, .25, .43, .57, .75)
            elif rear and pair == 0:
                body = bones['body']
                # Keep the raised paws below and inside the wing membranes' path.
                tuck = neutral + rear * Vector((-side * .55, -.58, -.54))
                target = body.location + body.rotation_euler.to_quaternion() @ tuck
                angle = -30 * rear
            elif move == 'arrive':
                root = wyrm_climb_root(t)
                if pair == 0:
                    grip = Vector((neutral.x, -.49, neutral.z))
                    lead = side < 0
                    target = grip.copy() if lead else wyrm_step(
                        grip + Vector((0, -.34, -.25)), grip, t, .015, .145, .34)
                    steps = ((.38, .54, .94), (.60, .75, 2.15), (.80, 1, 4.13)) if lead else (
                        (.50, .65, 1.45), (.69, .83, 3.00), (.87, 1, 4.13))
                    first_step = steps[0][0]
                    close = (1 if lead else ease(t, .085, .145)) * (1 - ease(t, first_step-.02, first_step+.06))
                    turn(name + 'claws', -76 * close)
                    for start, finish, forward in steps:
                        if t <= start:
                            break
                        target = wyrm_step(target, Vector((neutral.x, forward, neutral.z)), t, start, finish, .53)
                else:
                    start, finish = (.57, .79) if side < 0 else (.65, .85)
                    trailing = wyrm_climb_root(min(t, start)) + neutral + Vector((0, .19, .12))
                    target = wyrm_step(trailing, Vector((neutral.x, .23, neutral.z)), t, start, finish, .51)
                    target = wyrm_step(target, Vector((neutral.x, .79, neutral.z)), t, .86 + .03*(side > 0), 1, .24)
                target -= root
            braced = 1 - ease(t, .66, .87) if move == 'arrive' and pair == 0 else 0
            wyrm_paw(bones, rest, name, target, angle, braced)


def move_wyrm_spine(bones, turn, move, t):
    chest = bones['chest']
    hips = bones['hips']
    if move == 'arrive':
        first_pull = pulse(t, .09, .23, .32, .51)
        second_pull = pulse(t, .37, .54, .63, .79)
        hind_push = pulse(t, .55, .71, .84, 1)
        chest.location += Vector((.10 * (first_pull-second_pull), .12 * first_pull, -.19 * second_pull))
        hips.location += Vector((-.10 * (first_pull-second_pull), .24 * hind_push, .31 * hind_push))
        turn('chest', 12 * first_pull - 17 * second_pull, 8 * (first_pull-second_pull), -8 * (first_pull-second_pull))
        turn('hips', -12 * first_pull + 14 * hind_push, 8 * (second_pull-first_pull), 8 * (second_pull-first_pull))
        turn('tail0', 10 * first_pull - 18 * hind_push, 0, 12 * (first_pull-second_pull))
        turn('tail1', -9 * hind_push, 0, -9 * (first_pull-second_pull))
        turn('neck1', -11 * first_pull + 12 * second_pull, 0, -7 * first_pull)
    elif move == 'walk':
        stride = sin(2*pi*t)
        diagonal = sin(2*pi*t-pi/2)
        chest.location.x += .10 * stride
        hips.location.x -= .10 * stride
        turn('chest', 4 * diagonal, 5 * stride, 7 * stride)
        turn('hips', -5 * diagonal, -6 * stride, -9 * stride)
        turn('neck1', -3 * diagonal, -3 * stride, -6 * stride)
    elif move == 'breath':
        brace = pulse(t,.01,.15,.22,.38)
        chest.location.y -= .10 * brace
        turn('chest', 8 * brace, 0, -5 * brace)
        turn('hips', -5 * brace)
    elif move == 'tail':
        sweep = pulse(t,.05,.31,.41,.75)
        chest.location.x += .08 * sweep
        turn('chest', 0, -4 * sweep, -8 * sweep)
        turn('hips', -4 * sweep, 5 * sweep, 16 * sweep)
    elif move == 'rest':
        breathe = sin(pi*t)**2
        chest.location.z += .045 * breathe
        turn('chest', 2.5 * breathe)


def pose_wyrm_claps(bones, rest, turn, t, display):
    # Hold on the hind legs through two forward sweeps, reopening the wings between them.
    rear = pulse(t, .19, .322, .771, .91)
    brace = pulse(t, .126, .18, .225, .30)
    catch = pulse(t, .78, .89, .92, .97)
    scan = sin(2 * pi * t)
    tilt = 41 * rear
    pivot = Vector((0, -1.71, 0))
    bones['body'].location = pivot - Matrix.Rotation(radians(tilt), 3, 'X') @ pivot
    turn('body', tilt)
    turn('chest', 7 * rear - 5 * catch, 0, 4 * scan * rear)
    turn('hips', -8 * rear + 5 * catch)
    turn('neck0', (-8 + 1.5 * scan) * rear, 0, 2 * scan * rear)
    turn('neck1', -7 * rear)
    turn('skull', -9 * rear + 5 * brace - 4 * catch, 0, 8 * scan * rear)
    turn('jaw', -14 * rear - 4 * catch)
    turn('tail0', -tilt - 7 * rear, 0, -3 * scan)
    for i in range(1, 5):
        lag = i * .026
        swing = 4 * sin(2 * pi * (t - lag)) - 4 * sin(-2 * pi * lag)
        turn(f'tail{i}', -3 * rear * (1 - i / 5), 0, swing)
    blink = max(pulse(t, .107, .116, .125, .143), pulse(t, .769, .777, .789, .802))
    chest_rotation = bones['body'].rotation_euler.to_quaternion() @ bones['chest'].rotation_euler.to_quaternion()
    chest_inverse = chest_rotation.inverted()
    for side in (-1, 1):
        phase = t - .008*(side > 0)
        fan = pulse(phase, .224, .331, .787, .914)
        first = pulse(phase, .345, .427, .454, .533)
        second = pulse(phase, .564, .649, .676, .774)
        sweep = first + second
        wing = f'wing{side}'
        if display:
            settle = pulse(phase, .813, .869, .894, .959)
            turn(wing, 0, side * (10 - 19*fan + 10*settle), side * (-43 + 37*fan - 7*settle))
        else:
            turn(wing, 0, side * (23 - 32*fan), side * (-75 + 69*fan))
        open_wing = chest_rotation @ bones[wing].rotation_euler.to_quaternion()
        tip_x, tip_y, tip_z = WING_TIP
        tip = open_wing @ Vector((side * tip_x, tip_y, tip_z))
        # Yaw about the ground's vertical axis. The reared chest would aim a local yaw upward.
        forward = atan2(side * tip.x, tip.y)
        swing = Quaternion((0, 0, 1), side * forward * sweep)
        # Open the shoulder a little and roll the trailing web clear of the tucked forelegs.
        bones[wing].location = rest[wing] + chest_inverse @ Vector((side * .26, 0, .22)) * sweep
        roll = Quaternion((swing @ tip).normalized(), -side * radians(24) * sweep)
        bones[wing].rotation_euler = (chest_inverse @ roll @ swing @ open_wing).to_euler()
        eye = f'eye{side}'
        bones[eye].scale.z = 1 - .96 * blink
        bones[eye].location.x = rest[eye].x - side * .112 * blink
    place_wyrm_paws(bones, rest, turn, 'display' if display else 'wing', t, rear)


def wyrm_muzzle(bones):
    skull = bones['skull'].matrix_world
    upper = skull @ Vector((0, 1.32, -.30))
    lower = bones['jaw'].matrix_world @ Vector((0, 1.29, .12))
    # Seat the charge at the front of the opening, where the near fang cannot hide it.
    return upper.lerp(lower,.50) + skull.to_quaternion() @ Vector((0, .40, -.075))


def animate(c,moves,assets,palette,emissive):
    bones=c.bones
    rest={k:o.location.copy() for k,o in bones.items()}
    clips=[(m,1) for m in moves]+[(m,-1) for m in ('roll','hook','wing')]
    if c.name == 'void_wyrm':
        clips.append(('display', 1))
        for bone in bones.values():
            bone.rotation_mode = 'QUATERNION'
    if c.name == 'evercoil':
        clips.extend((move, 1) for move in COIL_SWIMS)
    axes = {}
    if c.name == 'evercoil':
        up = Vector((0, 0, 1))
        for j in range(4):
            for side in (-1, 1):
                direction = sum((rest[f'arm{j}_{side}{i}'] for i in range(1, 6)), Vector())
                axes[j, side] = up.cross(direction).normalized()
    frame = 0
    for move, side in clips:
        rotations = {}
        intervals = (WYRM_DISPLAY_INTERVALS if move == 'display'
                     else WYRM_INTERVALS if c.name == 'void_wyrm'
                     else EVERCOIL_INTERVALS if axes else 8)
        for sample in range(intervals + 1):
            t = sample / intervals
            frame += 1
            for k,o in bones.items():
                o.location=rest[k];o.rotation_euler=(0,0,0)
            def turn(k,x=0,y=0,z=0):
                if k in bones:bones[k].rotation_euler=tuple(map(radians,(x,y,z)))
            body=bones['body']
            cycle=sin(2*pi*t)
            if c.name != 'void_wyrm':
                body.location.z+=.035*cycle
            for i in range(3):
                for s in (-1,1):
                    gait=sin(2*pi*t+(i+(s>0))*pi) if move=='walk' else 0
                    turn(f'leg{i}_{s}0',20*gait)
                    turn(f'leg{i}_{s}1',-23*max(0,gait))
            if c.name=='old_flint':
                if move=='rest':
                    turn('skull',1.6*cycle,0,3.5*cycle)
                if move=='arrive':
                    fold=1-ease(t,.30,.88)
                    body.location.z-=.76*fold
                    for i in range(3):
                        for s in (-1,1):
                            turn(f'leg{i}_{s}0',0,s*68*fold)
                            turn(f'leg{i}_{s}1',0,-s*105*fold)
                if move=='roll':
                    tip=pulse(t,.13,.46,.66,1)
                    turn('body',0,-side*(83*tip-9*pulse(t,0,.13,.15,.24)))
                    turn('skull',-11*tip)
                if move=='shove':
                    # The long lower mandible skims the floor at maximum reach.
                    turn('skull',18*pulse(t,0,.32,.35,.6)-14.3*pulse(t,.34,.55,.70,1))
                    turn('body',-3.45*pulse(t,.25,.48,.60,1))
            elif c.name=='rift_hart':
                if move=='rest':
                    turn('skull',2.4*cycle,0,5.3*cycle)
                    turn('ear-1',0,0,-18*pulse(t,.05,.20,.25,.45))
                    turn('ear1',0,0,22*pulse(t,.43,.61,.65,.85))
                if move=='charge':
                    lean=pulse(t,.30,.5,.63,.96)
                    turn('neck0',-33*lean);turn('skull',-21*lean)
                    turn('leg0_-10',38*sin(t*pi*6)*pulse(t,0,.08,.30,.45)+30*lean)
                    turn('body',10*pulse(t,.63,.76,.80,1))
                if move=='hook':
                    turn('neck0',-26*pulse(t,.10,.35,.73,1),0,side*(38*pulse(t,0,.25,.33,.55)-52*pulse(t,.33,.55,.68,1)))
            elif c.name=='evercoil':
                lifting = move == 'walk'
                swimming = move in COIL_SWIMS
                gliding = lifting or swimming
                tucked = pulse(t, 0, .32, .39, .65) if lifting else 0
                thrust = pulse(t, .39, .58, .63, .86) if lifting else 0
                if gliding:
                    body.location.z += .055 * cycle
                if lifting:
                    body.location.z += .15 * pulse(t, .43, .65, .72, .91)
                if swimming:
                    travel = Vector((*COIL_SWIMS[move], 0))
                    wind = pulse(t, .06, .25, .30, .49)
                    stroke = pulse(t, .30, .57, .68, 1)
                    turn('body', -6 * travel.y * stroke, 6 * travel.x * stroke)
                body.location.z -= .065 * tucked
                for j in range(4):
                    drop, sweep = COIL_FOLD[j]
                    for s in (-1,1):
                        arm_name = f'arm{j}_{s}'
                        for i in range(8):
                            wave=sin(t*2*pi-j*.9-i*.52+(s*.38 if gliding else 0))
                            bend=wave*((6 if i<4 else 3) if gliding else (4 if i<4 else 2))
                            spread=0
                            # Let the shoulders pull the strike while the pre-curled tips follow.
                            reach = (1, 1, 1, .90, .60, .33, .15, .05)[i]
                            if move=='undertow':
                                if j==0:
                                    bend+=reach*(13*pulse(t,.08,.35,.45,.65)-7*pulse(t,.4,.62,.75,1))
                                    spread=s*reach*(-11*pulse(t,.05,.35,.43,.61)+14*pulse(t,.43,.64,.77,1))
                                else:bend+=11*reach*pulse(t,0,.3,.73,1)
                            bend *= (1 - tucked) ** 2
                            if swimming:
                                bend *= 1 - .60 * stroke
                            arm = bones[arm_name + str(i)]
                            rotation = Quaternion((0, 0, 1), radians(spread))
                            if i < 3 and tucked:
                                yaw = sweep * (1, .16, .08)[i]
                                fold = Quaternion(axes[j, s], radians(drop[i] * tucked))
                                rotation = rotation @ Quaternion((0, 0, 1), radians(-s * yaw * tucked)) @ fold
                            arm.rotation_euler = (rotation @ Quaternion((1, 0, 0), radians(bend))).to_euler()
                        if tucked:
                            gather_coil_arm(bones, rest, j, s, axes[j, s], tucked)
                        if thrust:
                            extend_coil_arm(bones, rest, arm_name, j, s, thrust)
                        if swimming and (wind or stroke):
                            # On a strafe, give the leading arms room to paddle across the belly.
                            reach = .57 if travel.x * s > 0 else 1
                            swim_coil_arm(bones, arm_name, travel, wind, stroke * reach)
            elif move in ('display', 'wing'):
                pose_wyrm_claps(bones, rest, turn, t, move == 'display')
            else:
                for s in (-1,1):
                    deploy=0
                    if move=='arrive':deploy=.12*pulse(t,.14,.46,.60,.90)
                    if move=='breath':deploy=.42*pulse(t,.05,.30,.65,1)
                    turn(f'wing{s}', 0, s*(23*(1-deploy)-7*deploy), -s*(75*(1-deploy)+6*deploy))
                if move=='arrive':
                    tilt = 20 * (1 - ease(t,.14,.82)) - 5 * pulse(t,.47,.64,.70,.92)
                    turn('body', tilt)
                    turn('neck0', -14 * pulse(t,.05,.16,.32,.67))
                if move=='walk':
                    body.location.z -= .04 * sin(2*pi*t) ** 2
                if move=='breath':
                    # Open ahead of the charge and hold the jaw through the beam.
                    open_jaw = pulse(t, 0, .19, .82, .98)
                    turn('jaw', -52 * open_jaw)
                    turn('neck0', 6 * open_jaw)
                    turn('neck1', 5 * open_jaw)
                    turn('skull', -13 * open_jaw)
                if move=='tail':
                    turn('skull',0,0,33*pulse(t,.04,.25,.55,1))
                for j in range(5):
                    lag=j*.035
                    lift=pulse(t,.02+lag,.40+lag,.44+lag,.58+lag) if move=='tail' else 0
                    turn('tail'+str(j),-14*lift,0,3*sin(2*pi*t-.4*j))
                move_wyrm_spine(bones, turn, move, t)
                place_wyrm_paws(bones, rest, turn, move, t)
            if c.name in ('old_flint','rift_hart'):
                stone_hunts.stance(c,move,t)
            for k,o in bones.items():
                if c.name == 'void_wyrm':
                    rotation = o.rotation_euler.to_quaternion()
                    if k in rotations and rotation.dot(rotations[k]) < 0:
                        rotation.negate()
                    rotations[k] = rotation
                    o.rotation_quaternion = rotation
                    o.keyframe_insert(data_path='rotation_quaternion',frame=frame)
                else:
                    o.keyframe_insert(data_path='rotation_euler',frame=frame)
                if k in ('body', 'chest', 'hips') or k.startswith(('eye', 'arm', 'leg', 'wing')):
                    o.keyframe_insert(data_path='location',frame=frame)
                if k.startswith('eye'):
                    o.keyframe_insert(data_path='scale',frame=frame)
    scene=bpy.context.scene
    scene.frame_end=max(scene.frame_end, frame)
    primitives=bytearray(); offset=0; neck=[]
    feet = {f'leg{pair}_{side}': {'sole': [], 'segments': []}
            for pair in (0,1) for side in (-1,1)} if c.name == 'void_wyrm' else {}
    for obj in c.meshes:
        mesh=obj.data;mesh.calc_loop_triangles()
        uv=mesh.uv_layers.new(name='Pixel coat')
        stone={'stone','shale','chalk','ridge','scale','loam'}
        soft={'hide','fur','shade','hoof','deep','rim'}
        leather={'mantle','quill','belly','membrane'}
        # One projection per polygon keeps the two triangles on each face continuous.
        for poly in mesh.polygons:
            mat=mesh.materials[poly.material_index].name
            if mat.startswith('wyrm_'):
                if mat in {'wyrm_membrane', 'wyrm_webshade'}:
                    web_x, web_y = normalize_web_uv(mesh, poly)
                    tile = 2
                else:
                    web_x = web_y = None
                    tile = 0 if mat in {'wyrm_rock', 'wyrm_shadow', 'wyrm_ridge', 'wyrm_belly',
                                        'wyrm_slatescale', 'wyrm_scute_edge'} else 3
            elif mat.startswith('coil_'):
                web_x = web_y = None
                tile = 3 if mat in emissive else 2 if mat == 'coil_underside' else 0
            elif mat in stone_hunts.PALETTE:
                web_x = web_y = None
                tile = 0 if mat in stone_hunts.ROCK else 2 if mat in stone_hunts.BONE else 3 if mat in emissive else 1
            else:
                web_x = web_y = None
                tile=0 if mat in stone or (c.name=='old_flint' and mat in soft) else 1 if mat in soft else 2 if mat in leather else 3
            if web_x is not None:
                for k, x, y in zip(poly.loop_indices, web_x, web_y):
                    uv.data[k].uv = ((2 + x * 59) / 128, 1 - (66 + y * 59) / 128)
                continue
            axis=max(range(3),key=lambda i:abs(poly.normal[i]))
            u,v=(i for i in range(3) if i!=axis)
            coords=[mesh.vertices[mesh.loops[k].vertex_index].co for k in poly.loop_indices]
            xmin=min(p[u] for p in coords);ymin=min(p[v] for p in coords)
            w=max(p[u] for p in coords)-xmin;h=max(p[v] for p in coords)-ymin
            density=min(20 if mat.startswith('coil_') else 12,60/max(.01,w,h))
            x=(tile%2)*64+1+(offset+poly.index*3)%max(1,int(61-w*density))
            y=(tile//2)*64+1+(offset//7+axis*5)%max(1,int(61-h*density))
            for k,p in zip(poly.loop_indices,coords):
                uv.data[k].uv=((x+(p[u]-xmin)*density)/128,1-(y+(p[v]-ymin)*density)/128)
        for tri in mesh.loop_triangles:
            mat=mesh.materials[tri.material_index].name
            group = 2 if mat in emissive else 1 if mat in WYRM_CRYSTAL_FACETS else 0
            primitives.extend(bytes([group])+bytes.fromhex(palette[mat]))
            for loop in reversed(tri.loops):
                v=mesh.loops[loop].vertex_index
                u,t=uv.data[loop].uv
                primitives.extend(struct.pack('>Hff',offset+v,u,1-t))
        if c.name=='void_wyrm' and obj.parent.name.rsplit('.',1)[-1] in ('neck0','neck1','skull','jaw','eye-1','eye1'):
            neck.append((offset,offset+len(mesh.vertices)))
        if feet:
            joint = obj.parent.name.rsplit('.',1)[-1]
            for name, foot in feet.items():
                if joint not in (name+'0', name+'1', name+'paw', name+'claws'):
                    continue
                if joint in (name+'0', name+'1'):
                    upper = joint.endswith('0')
                    axis = rest[name + ('1' if upper else 'paw')]
                    base, span = (0, .5) if upper else (.5, .5)
                    weights = [round(255 * (base + span * max(0,min(1,v.co.dot(axis)/axis.length_squared))))
                               for v in mesh.vertices]
                else:
                    weights = [255] * len(mesh.vertices)
                foot['segments'].append({'first':offset, 'weights':weights})
                if obj.name.startswith('Weight-bearing paw'):
                    foot['sole'] = [offset, offset+len(mesh.vertices)]
                break
        offset+=len(mesh.vertices)
    if neck:
        (assets/'animations').mkdir(exist_ok=True)
        path = [tuple(wyrm_climb_root(i/WYRM_INTERVALS).yz) for i in range(WYRM_INTERVALS+1)]
        (assets/'animations/wyrm_climb.json').write_text(json.dumps(path),encoding='utf8')
        assert all(foot['sole'] for foot in feet.values())
        (assets/'animations/wyrm_feet.json').write_text(json.dumps(list(feet.values())),encoding='utf8')
    poses=bytearray()
    pivots=[]
    wing_joints=[]
    breath_mouth=[]
    wing_start=1+clips.index(('wing',1))*(WYRM_INTERVALS+1)
    breath_start=1+clips.index(('breath',1))*(WYRM_INTERVALS+1)
    deforms = {obj for obj in c.meshes if obj.modifiers}
    for pose_frame in range(1, frame + 1):
        scene.frame_set(pose_frame)
        graph = bpy.context.evaluated_depsgraph_get() if deforms else None
        if neck:
            x,y,z=bones['neck0'].matrix_world.translation
            pivots.append((round(x,5),round(z,5),round(y,5)))
            if breath_start <= pose_frame <= breath_start+WYRM_INTERVALS:
                mx,my,mz = wyrm_muzzle(bones)
                breath_mouth.append((*pivots[-1],round(mx,5),round(mz,5),round(my,5)))
            if wing_start <= pose_frame <= wing_start+WYRM_INTERVALS:
                joints=[]
                for side in (-1, 1):
                    x,y,z=bones[f'wing{side}'].matrix_world @ Vector((side*WING_KNUCKLE[0],*WING_KNUCKLE[1:]))
                    joints.append((round(x,5),round(z,5),round(y,5)))
                wing_joints.append(joints)
        for obj in c.meshes:
            posed = obj.evaluated_get(graph) if obj in deforms else obj
            for vertex in posed.data.vertices:
                x,y,z=posed.matrix_world @ vertex.co
                poses.extend(struct.pack('>hhh',round(x*2048),round(z*2048),round(y*2048)))
    if neck:
        (assets/'animations/wyrm_neck.json').write_text(json.dumps({'ranges':neck,'pivots':pivots}),encoding='utf8')
        (assets/'animations/wyrm_wing.json').write_text(json.dumps(wing_joints),encoding='utf8')
        (assets/'animations/wyrm_breath.json').write_text(json.dumps(breath_mouth),encoding='utf8')
    path=assets/'models/entity'/f'{c.name}.bin.gz'
    write_creature(path, offset, primitives, poses)


def normalize_web_uv(mesh, polygon):
    # Both sides of the continuous membrane get one projection from the local spar origin.
    points = [mesh.vertices[mesh.loops[k].vertex_index].co for k in polygon.loop_indices]
    return [abs(point.x) / 5.25 for point in points], [(point.y + 2.85) / 3.43 for point in points]
