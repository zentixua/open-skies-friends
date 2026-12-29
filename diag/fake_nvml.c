/* A stand-in for NVIDIA's libnvidia-ml.so.1, for check_play.py; with -DCRASH it crashes at the third row. */
#include <stddef.h>
static int rows;
int nvmlInit_v2(void) { return 0; }
const char *nvmlErrorString(int r) { (void)r; return "an error"; }
int nvmlDeviceGetCount_v2(unsigned *n) { *n = 1; return 0; }
int nvmlDeviceGetHandleByIndex_v2(unsigned i, void **d) { (void)i; *d = &rows; return 0; }
int nvmlDeviceGetUtilizationRates(void *d, unsigned *u) {
    (void)d; u[0] = 35; u[1] = 10;
#ifdef CRASH
    if (++rows == 3) *(volatile int *)NULL = 1;
#endif
    return 0;
}
int nvmlDeviceGetMemoryInfo(void *d, unsigned long long *m) {
    (void)d; m[0] = 8188ULL << 20; m[1] = 6954ULL << 20; m[2] = 1234ULL << 20; return 0;
}
int nvmlDeviceGetClockInfo(void *d, int type, unsigned *mhz) { (void)d; *mhz = type == 0 ? 2100 : 8000; return 0; }
int nvmlDeviceGetTemperature(void *d, int sensor, unsigned *c) { (void)d; (void)sensor; *c = 55; return 0; }
int nvmlDeviceGetPowerUsage(void *d, unsigned *mw) { (void)d; *mw = 45230; return 0; }
int nvmlDeviceGetPerformanceState(void *d, int *p) { (void)d; (void)p; return 3; /* not supported */ }
