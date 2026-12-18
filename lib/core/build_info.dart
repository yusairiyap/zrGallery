/// Version details stamped in by the GitHub Actions build.
///
/// The build passes `--dart-define=GIT_SHA=<short commit>` and
/// `--dart-define=BUILD_NUMBER=<run number>`. A local build shows "dev".
const String appVersion = String.fromEnvironment(
  'GIT_SHA',
  defaultValue: 'dev',
);

/// The GitHub Actions run number, or empty for a local build.
const String appBuild = String.fromEnvironment('BUILD_NUMBER');
