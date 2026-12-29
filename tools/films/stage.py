"""Light, camera and the renderer."""
import bpy, math, os
from mathutils import Vector
from toon import link, Mat, srgb

def start(w, h, samples=48, fps=30, gpu=False):
    bpy.ops.wm.read_factory_settings(use_empty=True); s = bpy.context.scene; s.render.engine = 'CYCLES'; c = s.cycles
    c.samples = samples; c.use_adaptive_sampling = True; c.adaptive_threshold = .03; c.use_denoising = True; c.denoiser = 'OPENIMAGEDENOISE'; c.max_bounces = 5; c.diffuse_bounces = 3; c.glossy_bounces = 3; c.caustics_reflective = c.caustics_refractive = False; c.sample_clamp_indirect = 4
    if gpu:
        p = bpy.context.preferences.addons['cycles'].preferences; p.compute_device_type = 'OPTIX'; p.get_devices()
        for d in p.devices: d.use = d.type == 'OPTIX'
        c.device = 'GPU'
        if hasattr(c, 'denoising_use_gpu'): c.denoising_use_gpu = True
        c.denoising_prefilter = 'FAST'; s.render.threads_mode = 'FIXED'; s.render.threads = 8
    s.render.use_persistent_data = True; s.render.resolution_x = w; s.render.resolution_y = h; s.render.fps = fps; s.view_settings.view_transform = 'Khronos PBR Neutral'; s.view_settings.exposure = -.1  # keeps strong colours strong
    return s

def aim(o, at): o.rotation_euler = (Vector(at) - o.location).to_track_quat('-Z', 'Y').to_euler(); return o

def light(name, loc, at, size, power, colour='#ffffff'):
    l = bpy.data.lights.new(name, 'AREA'); l.shape = 'DISK'; l.size = size; l.energy = power; l.color = srgb(colour)[:3]; o = link(bpy.data.objects.new(name, l)); o.location = loc; return aim(o, at)

def studio(at=(0, 0, 0), k=1.0, sky='#dfeaf5', strength=.5):
    """A large warm window from the left, a cool one from the right, and a rim of light from behind."""
    w = bpy.data.worlds.new('sky'); bpy.context.scene.world = w; w.use_nodes = True; b = w.node_tree.nodes['Background']; b.inputs[0].default_value = srgb(sky); b.inputs[1].default_value = strength; x, y, z = at
    light('key', (x - 4.2 * k, y - 5.5 * k, z + 4.6 * k), at, 3.4 * k, 900 * k * k, '#fff0dc'); light('fill', (x + 5.5 * k, y - 4.5 * k, z + 1.5 * k), at, 5 * k, 300 * k * k, '#dbe8ff'); light('rim', (x + 2.6 * k, y + 4.5 * k, z + 4.2 * k), at, 2.2 * k, 800 * k * k, '#ffe7c9')

def camera(loc, at, lens=60):
    c = bpy.data.cameras.new('camera'); c.lens = lens; o = link(bpy.data.objects.new('camera', c)); o.location = loc; bpy.context.scene.camera = aim(o, at); return o

def shoot(path):
    """One picture, without the renderer's chatter."""
    bpy.context.scene.render.filepath = path; fd = os.dup(1); n = os.open(os.devnull, os.O_WRONLY); os.dup2(n, 1)
    try: bpy.ops.render.render(write_still=True)
    finally: os.dup2(fd, 1); os.close(fd); os.close(n)
