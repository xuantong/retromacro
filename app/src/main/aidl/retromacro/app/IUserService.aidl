package retromacro.app;

interface IUserService {
    // Transaction 16777114 is reserved by the Shizuku server for stopping this service.
    void destroy() = 16777114;

    // Execute the whole absolute-offset timeline in one Binder call on the shell-UID side.
    String execute(in long[] offsetsNanos, in int[] actions, in int[] keyCodes, int source, int deviceId, long generation, long latenessBudgetNanos) = 1;

    void cancel() = 2;

    String getInfo() = 3;

    // The app cannot read another app's Android/data (scoped storage) even with
    // MANAGE_EXTERNAL_STORAGE; the shell-UID UserService can, so it reads the
    // real RetroArch config for us.
    String readText(in String path) = 4;

    // Independent held direction keys for the GameSir HAT/axis relay. Unlike
    // execute(), these stay down until released (no timeline finally-release).
    void holdDirectionKey(int keyCode, int source, int deviceId) = 5;
    void releaseDirectionKey(int keyCode) = 6;
    void releaseAllDirectionKeys() = 7;

    // Reject work prepared before cancel(), including work not yet received by Binder.
    long getCancellationGeneration() = 8;

    // Focused task metadata, to reconcile delayed accessibility window events.
    String getForegroundPackage() = 9;

    // Only the supported short names from the standard MAME folder.
    String[] installedArcadeGames() = 10;
}
