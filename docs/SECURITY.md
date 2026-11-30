# Security and privacy

ACIT playback uses files explicitly selected through the platform picker or generated color bars. It requires no physical camera access. The standalone Android camera test APK uses a standard CAMERA grant to inspect a designated fixture. Android debug playback also exercises a private, non-exported consumer service in a separate process through shared memory. The release manifest excludes that service and the capture permissions. Closing the session releases the source and preview. The iOS worker releases temporary security-scoped URL access. [Package verification](TEST_REPORT.md#hosted-verification)

System provider verification uses a dedicated lab image and a designated camera ID with independent capture evidence. [Lab scope](CAMERA_HAL_INJECTION.md)
