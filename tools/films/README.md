# The films of the watching game

Everything is built by code (`toon.py`, `cast.py`, `animals.py`, `garden.py`) and rendered with
Blender's Cycles; no picture, model or film from anywhere else is in it. Because a formula places
every eye, mouth and toy, the place of each is known in every frame and can be compared with where
the child looks.

    pip install bpy            # Blender as a Python module
    python3 try_garden.py small /tmp/out

`stage.start(..., gpu=True)` uses an NVIDIA card.

Rules for the films that measure something: the ground behind stays still and soft, no cuts, one
thing moves at a time, and left and right are the same film mirrored.
