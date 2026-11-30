# Security and privacy

ACIT handles frames in its own process using files explicitly selected through the platform picker or generated color bars. App-local playback needs no physical camera access or background session. The optional debug Camera2 test uses an explicit permission grant to inspect a designated AVD fixture. Closing the session releases the source and preview. The iOS worker releases its temporary security-scoped URL access.

The current apps do not register system camera providers or inject into another process. For system integration tests, use a separate dedicated lab image with a designated camera ID and independent capture evidence. Prevent unowned apps from becoming test targets.
