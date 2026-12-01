/*
 * TripleA.exe: starts bin\triplea.jar with the bundled Java runtime from runtime\.
 *
 * Build (MinGW-w64, e.g. from Strawberry Perl; build-package.ps1 does this):
 *   windres launcher.rc -O coff -o launcher.res
 *   gcc -O2 -municode -mwindows launcher.c launcher.res -o TripleA.exe
 *
 * The error messages are shown to players and stay German, like the rest of what players read.
 */
#include <windows.h>
#include <stdio.h>
#include <wchar.h>

static void fail(const wchar_t *message) {
  MessageBoxW(NULL, message, L"TripleA", MB_OK | MB_ICONERROR);
}

int WINAPI wWinMain(HINSTANCE instance, HINSTANCE previous, PWSTR args, int show) {
  (void) instance;
  (void) previous;
  (void) show;

  wchar_t dir[MAX_PATH];
  if (GetModuleFileNameW(NULL, dir, MAX_PATH) == 0) {
    fail(L"TripleA konnte nicht gestartet werden.");
    return 1;
  }
  wchar_t *slash = wcsrchr(dir, L'\\');
  if (slash != NULL) {
    *slash = L'\0';
  }

  wchar_t java[MAX_PATH + 64];
  swprintf(java, sizeof java / sizeof java[0], L"%ls\\runtime\\bin\\javaw.exe", dir);
  if (GetFileAttributesW(java) == INVALID_FILE_ATTRIBUTES) {
    fail(L"Der Ordner 'runtime' fehlt. Bitte den kompletten TripleA-Ordner entpacken.");
    return 1;
  }

  wchar_t command[4 * MAX_PATH + 32768];
  swprintf(
      command,
      sizeof command / sizeof command[0],
      L"\"%ls\" --enable-native-access=ALL-UNNAMED -jar \"%ls\\bin\\triplea.jar\" %ls",
      java,
      dir,
      args != NULL ? args : L"");

  STARTUPINFOW startup = {0};
  startup.cb = sizeof startup;
  PROCESS_INFORMATION process = {0};
  if (!CreateProcessW(java, command, NULL, NULL, FALSE, 0, NULL, dir, &startup, &process)) {
    fail(L"TripleA konnte nicht gestartet werden.");
    return 1;
  }
  CloseHandle(process.hThread);
  CloseHandle(process.hProcess);
  return 0;
}
