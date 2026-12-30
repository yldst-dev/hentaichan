using System;
using System.ComponentModel;
using System.IO;
using System.Reflection;
using System.Threading.Tasks;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Input;
using System.Windows.Media;
using System.Windows.Media.Effects;
using System.Windows.Media.Imaging;
using System.Windows.Shapes;
using Forms = System.Windows.Forms;

namespace HentaiChanInstaller
{
    public sealed class InstallerWindow : Window
    {
        private sealed class Palette
        {
            public SolidColorBrush CardBg;
            public SolidColorBrush CardBorder;
            public SolidColorBrush LeftBg;
            public SolidColorBrush AccentCircleA;
            public SolidColorBrush AccentCircleB;
            public SolidColorBrush AccentCircleC;
            public SolidColorBrush BadgeBg;
            public SolidColorBrush BadgeFg;
            public SolidColorBrush ChipBg;
            public SolidColorBrush ChipFg;
            public SolidColorBrush TextPrimary;
            public SolidColorBrush TextSecondary;
            public SolidColorBrush InputBg;
            public SolidColorBrush InputBorder;
            public SolidColorBrush PrimaryBg;
            public SolidColorBrush PrimaryHoverBg;
            public SolidColorBrush PrimaryFg;
            public SolidColorBrush SecondaryBg;
            public SolidColorBrush SecondaryHoverBg;
            public SolidColorBrush SecondaryFg;
            public SolidColorBrush DangerBg;
            public SolidColorBrush DangerHoverBg;
            public SolidColorBrush DangerFg;
            public SolidColorBrush ProgressTrack;
            public SolidColorBrush SuccessBg;
            public SolidColorBrush SuccessFg;
            public SolidColorBrush CaptionHover;
        }

        private readonly string _setupExePath;
        private readonly InstallerOptions _options;
        private readonly Palette _palette;
        private readonly FontFamily _appFont;

        private readonly Grid _pageHost;
        private TextBox _pathTextBox;
        private CheckBox _desktopShortcutBox;
        private CheckBox _startMenuShortcutBox;
        private CheckBox _launchAfterBox;
        private CheckBox _removeUserDataBox;

        private TextBlock _progressTitle;
        private TextBlock _progressPercent;
        private TextBlock _progressStatus;
        private Border _progressTrack;
        private Border _progressFill;

        private bool _isBusy;

        public InstallerWindow(string setupExePath, InstallerOptions options)
        {
            _setupExePath = setupExePath;
            _options = options;
            _palette = CreatePalette(InstallerEngine.IsWindowsLightTheme());
            _appFont = new FontFamily("Segoe UI Variable, Malgun Gothic, Segoe UI");

            Title = options.IsUninstall ? "HentaiChan 제거" : "HentaiChan 설치";
            Width = 688;
            Height = 468;
            WindowStartupLocation = WindowStartupLocation.CenterScreen;
            ResizeMode = ResizeMode.NoResize;
            WindowStyle = WindowStyle.None;
            AllowsTransparency = true;
            Background = Brushes.Transparent;
            FontFamily = _appFont;

            Border shadowHost = new Border
            {
                Margin = new Thickness(14),
                CornerRadius = new CornerRadius(20),
                Background = _palette.CardBg,
                BorderBrush = _palette.CardBorder,
                BorderThickness = new Thickness(1),
                Effect = new DropShadowEffect
                {
                    BlurRadius = 24,
                    ShadowDepth = 6,
                    Opacity = 0.28,
                    Color = Colors.Black
                }
            };

            Grid rootGrid = new Grid();
            rootGrid.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(232) });
            rootGrid.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
            rootGrid.SizeChanged += delegate
            {
                if (rootGrid.ActualWidth > 0 && rootGrid.ActualHeight > 0)
                {
                    RectangleGeometry clip = new RectangleGeometry(
                        new Rect(0, 0, rootGrid.ActualWidth, rootGrid.ActualHeight),
                        19,
                        19);
                    clip.Freeze();
                    rootGrid.Clip = clip;
                }
            };

            UIElement leftPane = BuildLeftBrandPane();
            Grid.SetColumn(leftPane, 0);
            rootGrid.Children.Add(leftPane);

            Grid rightShell = new Grid();
            rightShell.RowDefinitions.Add(new RowDefinition { Height = new GridLength(42) });
            rightShell.RowDefinitions.Add(new RowDefinition { Height = new GridLength(1, GridUnitType.Star) });
            Grid.SetColumn(rightShell, 1);

            UIElement topBar = BuildTopTitleBar();
            Grid.SetRow(topBar, 0);
            rightShell.Children.Add(topBar);

            _pageHost = new Grid
            {
                Margin = new Thickness(28, 6, 28, 26)
            };
            Grid.SetRow(_pageHost, 1);
            rightShell.Children.Add(_pageHost);

            rootGrid.Children.Add(rightShell);
            shadowHost.Child = rootGrid;
            Content = shadowHost;

            if (_options.IsUninstall)
            {
                ShowUninstallReadyPage();
            }
            else if (_options.IsUpdate)
            {
                ShowProgressPage("HentaiChan 업데이트 중");
                Loaded += delegate { StartInstallFlow(true, true, true); };
            }
            else
            {
                ShowInstallReadyPage();
            }
        }

        protected override void OnClosing(CancelEventArgs e)
        {
            if (_isBusy)
            {
                e.Cancel = true;
                return;
            }
            base.OnClosing(e);
        }

        private UIElement BuildLeftBrandPane()
        {
            Border leftBorder = new Border
            {
                Background = _palette.LeftBg,
                CornerRadius = new CornerRadius(19, 0, 0, 19),
                ClipToBounds = true
            };
            leftBorder.MouseLeftButtonDown += HandleWindowDrag;

            Grid container = new Grid();

            Canvas decor = new Canvas { IsHitTestVisible = false };
            Ellipse c1 = new Ellipse { Width = 170, Height = 170, Fill = _palette.AccentCircleA };
            Canvas.SetLeft(c1, 125);
            Canvas.SetTop(c1, -55);
            decor.Children.Add(c1);

            Ellipse c2 = new Ellipse { Width = 140, Height = 140, Fill = _palette.AccentCircleB };
            Canvas.SetLeft(c2, -45);
            Canvas.SetTop(c2, 330);
            decor.Children.Add(c2);

            Ellipse c3 = new Ellipse { Width = 96, Height = 96, Fill = _palette.AccentCircleC };
            Canvas.SetLeft(c3, 150);
            Canvas.SetTop(c3, 355);
            decor.Children.Add(c3);
            container.Children.Add(decor);

            StackPanel brandStack = new StackPanel
            {
                Margin = new Thickness(24, 34, 24, 24),
                VerticalAlignment = VerticalAlignment.Stretch
            };

            Border iconFrame = new Border
            {
                Width = 76,
                Height = 76,
                CornerRadius = new CornerRadius(20),
                Background = _palette.CardBg,
                BorderBrush = _palette.CardBorder,
                BorderThickness = new Thickness(1),
                HorizontalAlignment = HorizontalAlignment.Left,
                Padding = new Thickness(8)
            };
            BitmapImage iconBitmap = LoadEmbeddedIcon();
            if (iconBitmap != null)
            {
                iconFrame.Child = new Image
                {
                    Source = iconBitmap,
                    Stretch = Stretch.Uniform
                };
            }
            brandStack.Children.Add(iconFrame);

            brandStack.Children.Add(new TextBlock
            {
                Text = "HentaiChan",
                FontSize = 24,
                FontWeight = FontWeights.Bold,
                Foreground = _palette.TextPrimary,
                Margin = new Thickness(0, 18, 0, 6)
            });

            Border versionBadge = new Border
            {
                Background = _palette.BadgeBg,
                CornerRadius = new CornerRadius(11),
                Padding = new Thickness(10, 4, 10, 4),
                HorizontalAlignment = HorizontalAlignment.Left
            };
            versionBadge.Child = new TextBlock
            {
                Text = "v" + InstallerEngine.GetInstallerVersion() + " · Windows",
                FontSize = 11.5,
                FontWeight = FontWeights.SemiBold,
                Foreground = _palette.BadgeFg
            };
            brandStack.Children.Add(versionBadge);

            brandStack.Children.Add(new TextBlock
            {
                Text = "크로스 플랫폼 만화 뷰어",
                FontSize = 12.5,
                Foreground = _palette.TextSecondary,
                Margin = new Thickness(0, 12, 0, 22)
            });

            string[] highlights = new[]
            {
                "통합 타이틀바 및 고주사율 지원",
                "SNI · DoH 검열 우회 내장",
                "실행 시 자동 업데이트 지원"
            };
            foreach (string item in highlights)
            {
                Border chip = new Border
                {
                    Background = _palette.ChipBg,
                    CornerRadius = new CornerRadius(10),
                    Padding = new Thickness(11, 7, 11, 7),
                    Margin = new Thickness(0, 0, 0, 8)
                };
                chip.Child = new TextBlock
                {
                    Text = item,
                    FontSize = 11.5,
                    FontWeight = FontWeights.Medium,
                    Foreground = _palette.ChipFg
                };
                brandStack.Children.Add(chip);
            }

            container.Children.Add(brandStack);
            leftBorder.Child = container;
            return leftBorder;
        }

        private UIElement BuildTopTitleBar()
        {
            Grid bar = new Grid { Background = Brushes.Transparent };
            bar.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
            bar.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
            bar.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
            bar.MouseLeftButtonDown += HandleWindowDrag;

            TextBlock caption = new TextBlock
            {
                Text = _options.IsUninstall ? "제거 관리자" : "설치 관리자",
                FontSize = 12,
                FontWeight = FontWeights.Medium,
                Foreground = _palette.TextSecondary,
                VerticalAlignment = VerticalAlignment.Center,
                Margin = new Thickness(28, 2, 0, 0)
            };
            Grid.SetColumn(caption, 0);
            bar.Children.Add(caption);

            Button minBtn = CreateCaptionButton("—", false, delegate { WindowState = WindowState.Minimized; });
            Grid.SetColumn(minBtn, 1);
            bar.Children.Add(minBtn);

            Button closeBtn = CreateCaptionButton("✕", true, delegate
            {
                if (!_isBusy) Close();
            });
            Grid.SetColumn(closeBtn, 2);
            bar.Children.Add(closeBtn);

            return bar;
        }

        private void ShowInstallReadyPage()
        {
            _pageHost.Children.Clear();
            Grid layout = new Grid();
            layout.RowDefinitions.Add(new RowDefinition { Height = GridLength.Auto });
            layout.RowDefinitions.Add(new RowDefinition { Height = new GridLength(1, GridUnitType.Star) });
            layout.RowDefinitions.Add(new RowDefinition { Height = GridLength.Auto });

            StackPanel header = new StackPanel();
            header.Children.Add(new TextBlock
            {
                Text = "HentaiChan 설치",
                FontSize = 22,
                FontWeight = FontWeights.Bold,
                Foreground = _palette.TextPrimary
            });
            header.Children.Add(new TextBlock
            {
                Text = "설치 경로와 바로가기 옵션을 확인한 뒤 설치를 시작하세요.",
                FontSize = 13,
                Foreground = _palette.TextSecondary,
                Margin = new Thickness(0, 6, 0, 20)
            });
            Grid.SetRow(header, 0);
            layout.Children.Add(header);

            StackPanel body = new StackPanel();
            body.Children.Add(new TextBlock
            {
                Text = "설치 위치",
                FontSize = 12,
                FontWeight = FontWeights.SemiBold,
                Foreground = _palette.TextSecondary,
                Margin = new Thickness(0, 0, 0, 7)
            });

            Grid pathRow = new Grid { Margin = new Thickness(0, 0, 0, 18) };
            pathRow.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
            pathRow.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(10) });
            pathRow.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });

            Border inputBox = new Border
            {
                Background = _palette.InputBg,
                BorderBrush = _palette.InputBorder,
                BorderThickness = new Thickness(1),
                CornerRadius = new CornerRadius(12),
                Padding = new Thickness(12, 8, 12, 8)
            };
            _pathTextBox = new TextBox
            {
                Text = _options.InstallDir,
                Background = Brushes.Transparent,
                BorderThickness = new Thickness(0),
                Foreground = _palette.TextPrimary,
                CaretBrush = _palette.PrimaryBg,
                FontSize = 12.5,
                VerticalContentAlignment = VerticalAlignment.Center
            };
            inputBox.Child = _pathTextBox;
            Grid.SetColumn(inputBox, 0);
            pathRow.Children.Add(inputBox);

            Button browseBtn = CreatePillButton("변경", false, false, HandleBrowseDirectory);
            browseBtn.MinWidth = 68;
            browseBtn.Height = 38;
            Grid.SetColumn(browseBtn, 2);
            pathRow.Children.Add(browseBtn);
            body.Children.Add(pathRow);

            _desktopShortcutBox = CreateStyledCheckBox("바탕화면 바로가기 만들기", true);
            _startMenuShortcutBox = CreateStyledCheckBox("시작 메뉴에 HentaiChan 추가", true);
            _launchAfterBox = CreateStyledCheckBox("설치 완료 후 바로 실행", true);

            body.Children.Add(_desktopShortcutBox);
            body.Children.Add(_startMenuShortcutBox);
            body.Children.Add(_launchAfterBox);

            Grid.SetRow(body, 1);
            layout.Children.Add(body);

            Grid footer = new Grid { Margin = new Thickness(0, 12, 0, 0) };
            footer.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
            footer.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });

            TextBlock hint = new TextBlock
            {
                Text = "관리자 권한 없이 현재 계정에 설치됩니다.",
                FontSize = 11.5,
                Foreground = _palette.TextSecondary,
                VerticalAlignment = VerticalAlignment.Center
            };
            Grid.SetColumn(hint, 0);
            footer.Children.Add(hint);

            Button installBtn = CreatePillButton("설치 시작", true, false, delegate
            {
                _options.InstallDir = _pathTextBox.Text;
                bool desktop = _desktopShortcutBox.IsChecked == true;
                bool startMenu = _startMenuShortcutBox.IsChecked == true;
                bool relaunch = _launchAfterBox.IsChecked == true;
                ShowProgressPage("HentaiChan 설치 중");
                StartInstallFlow(desktop, startMenu, relaunch);
            });
            installBtn.MinWidth = 132;
            installBtn.Height = 42;
            Grid.SetColumn(installBtn, 1);
            footer.Children.Add(installBtn);

            Grid.SetRow(footer, 2);
            layout.Children.Add(footer);

            _pageHost.Children.Add(layout);
        }

        private void ShowUninstallReadyPage()
        {
            _pageHost.Children.Clear();
            Grid layout = new Grid();
            layout.RowDefinitions.Add(new RowDefinition { Height = GridLength.Auto });
            layout.RowDefinitions.Add(new RowDefinition { Height = new GridLength(1, GridUnitType.Star) });
            layout.RowDefinitions.Add(new RowDefinition { Height = GridLength.Auto });

            StackPanel header = new StackPanel();
            header.Children.Add(new TextBlock
            {
                Text = "HentaiChan 제거",
                FontSize = 22,
                FontWeight = FontWeights.Bold,
                Foreground = _palette.TextPrimary
            });
            header.Children.Add(new TextBlock
            {
                Text = "설치된 HentaiChan 앱과 바로가기를 시스템에서 제거합니다.",
                FontSize = 13,
                Foreground = _palette.TextSecondary,
                Margin = new Thickness(0, 6, 0, 20)
            });
            Grid.SetRow(header, 0);
            layout.Children.Add(header);

            StackPanel body = new StackPanel();
            Border infoCard = new Border
            {
                Background = _palette.InputBg,
                BorderBrush = _palette.InputBorder,
                BorderThickness = new Thickness(1),
                CornerRadius = new CornerRadius(12),
                Padding = new Thickness(14, 12, 14, 12),
                Margin = new Thickness(0, 0, 0, 18)
            };
            infoCard.Child = new TextBlock
            {
                Text = "제거 대상 폴더\n" + _options.InstallDir,
                FontSize = 12,
                Foreground = _palette.TextSecondary,
                TextWrapping = TextWrapping.Wrap
            };
            body.Children.Add(infoCard);

            _removeUserDataBox = CreateStyledCheckBox("북마크, 읽기 기록, 캐시 데이터도 함께 삭제", false);
            body.Children.Add(_removeUserDataBox);

            Grid.SetRow(body, 1);
            layout.Children.Add(body);

            StackPanel actions = new StackPanel
            {
                Orientation = Orientation.Horizontal,
                HorizontalAlignment = HorizontalAlignment.Right
            };
            Button cancelBtn = CreatePillButton("취소", false, false, delegate { Close(); });
            cancelBtn.MinWidth = 88;
            cancelBtn.Height = 40;
            cancelBtn.Margin = new Thickness(0, 0, 10, 0);
            actions.Children.Add(cancelBtn);

            Button uninstallBtn = CreatePillButton("제거하기", true, true, delegate
            {
                bool wipeData = _removeUserDataBox.IsChecked == true;
                ShowProgressPage("HentaiChan 제거 중");
                StartUninstallFlow(wipeData);
            });
            uninstallBtn.MinWidth = 116;
            uninstallBtn.Height = 40;
            actions.Children.Add(uninstallBtn);

            Grid.SetRow(actions, 2);
            layout.Children.Add(actions);

            _pageHost.Children.Add(layout);
        }

        private void ShowProgressPage(string titleText)
        {
            _pageHost.Children.Clear();
            StackPanel panel = new StackPanel
            {
                VerticalAlignment = VerticalAlignment.Center
            };

            _progressTitle = new TextBlock
            {
                Text = titleText,
                FontSize = 21,
                FontWeight = FontWeights.Bold,
                Foreground = _palette.TextPrimary,
                Margin = new Thickness(0, 0, 0, 10)
            };
            panel.Children.Add(_progressTitle);

            Grid statusRow = new Grid { Margin = new Thickness(0, 0, 0, 14) };
            statusRow.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
            statusRow.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });

            _progressStatus = new TextBlock
            {
                Text = "준비 중...",
                FontSize = 13,
                Foreground = _palette.TextSecondary,
                TextTrimming = TextTrimming.CharacterEllipsis
            };
            Grid.SetColumn(_progressStatus, 0);
            statusRow.Children.Add(_progressStatus);

            _progressPercent = new TextBlock
            {
                Text = "0%",
                FontSize = 13,
                FontWeight = FontWeights.SemiBold,
                Foreground = _palette.PrimaryBg,
                Margin = new Thickness(12, 0, 0, 0)
            };
            Grid.SetColumn(_progressPercent, 1);
            statusRow.Children.Add(_progressPercent);
            panel.Children.Add(statusRow);

            _progressTrack = new Border
            {
                Height = 10,
                CornerRadius = new CornerRadius(5),
                Background = _palette.ProgressTrack,
                ClipToBounds = true
            };
            _progressFill = new Border
            {
                Height = 10,
                Width = 18,
                CornerRadius = new CornerRadius(5),
                Background = _palette.PrimaryBg,
                HorizontalAlignment = HorizontalAlignment.Left
            };
            _progressTrack.Child = _progressFill;
            panel.Children.Add(_progressTrack);

            _pageHost.Children.Add(panel);
        }

        private void ShowCompletePage(string heading, string subtitle, bool showLaunchApp)
        {
            _pageHost.Children.Clear();
            Grid layout = new Grid();
            layout.RowDefinitions.Add(new RowDefinition { Height = new GridLength(1, GridUnitType.Star) });
            layout.RowDefinitions.Add(new RowDefinition { Height = GridLength.Auto });

            StackPanel center = new StackPanel
            {
                VerticalAlignment = VerticalAlignment.Center
            };

            Border checkBadge = new Border
            {
                Width = 56,
                Height = 56,
                CornerRadius = new CornerRadius(28),
                Background = _palette.SuccessBg,
                HorizontalAlignment = HorizontalAlignment.Left,
                Margin = new Thickness(0, 0, 0, 18)
            };
            checkBadge.Child = new TextBlock
            {
                Text = "✓",
                FontSize = 26,
                FontWeight = FontWeights.Bold,
                Foreground = _palette.SuccessFg,
                HorizontalAlignment = HorizontalAlignment.Center,
                VerticalAlignment = VerticalAlignment.Center
            };
            center.Children.Add(checkBadge);

            center.Children.Add(new TextBlock
            {
                Text = heading,
                FontSize = 22,
                FontWeight = FontWeights.Bold,
                Foreground = _palette.TextPrimary,
                Margin = new Thickness(0, 0, 0, 8)
            });

            center.Children.Add(new TextBlock
            {
                Text = subtitle,
                FontSize = 13,
                Foreground = _palette.TextSecondary,
                TextWrapping = TextWrapping.Wrap
            });
            Grid.SetRow(center, 0);
            layout.Children.Add(center);

            StackPanel buttons = new StackPanel
            {
                Orientation = Orientation.Horizontal,
                HorizontalAlignment = HorizontalAlignment.Right
            };
            if (showLaunchApp)
            {
                Button closeBtn = CreatePillButton("닫기", false, false, delegate { Close(); });
                closeBtn.MinWidth = 84;
                closeBtn.Height = 42;
                closeBtn.Margin = new Thickness(0, 0, 10, 0);
                buttons.Children.Add(closeBtn);

                Button launchBtn = CreatePillButton("HentaiChan 실행", true, false, delegate
                {
                    InstallerEngine.LaunchInstalledApp(_options.InstallDir);
                    Close();
                });
                launchBtn.MinWidth = 148;
                launchBtn.Height = 42;
                buttons.Children.Add(launchBtn);
            }
            else
            {
                Button doneBtn = CreatePillButton("완료", true, false, delegate { Close(); });
                doneBtn.MinWidth = 112;
                doneBtn.Height = 42;
                buttons.Children.Add(doneBtn);
            }

            Grid.SetRow(buttons, 1);
            layout.Children.Add(buttons);
            _pageHost.Children.Add(layout);
        }

        private void ShowErrorPage(string message)
        {
            _pageHost.Children.Clear();
            Grid layout = new Grid();
            layout.RowDefinitions.Add(new RowDefinition { Height = new GridLength(1, GridUnitType.Star) });
            layout.RowDefinitions.Add(new RowDefinition { Height = GridLength.Auto });

            StackPanel body = new StackPanel { VerticalAlignment = VerticalAlignment.Center };
            body.Children.Add(new TextBlock
            {
                Text = "작업을 완료하지 못했습니다",
                FontSize = 20,
                FontWeight = FontWeights.Bold,
                Foreground = _palette.TextPrimary,
                Margin = new Thickness(0, 0, 0, 10)
            });
            body.Children.Add(new TextBlock
            {
                Text = message,
                FontSize = 13,
                Foreground = _palette.TextSecondary,
                TextWrapping = TextWrapping.Wrap
            });
            Grid.SetRow(body, 0);
            layout.Children.Add(body);

            StackPanel actions = new StackPanel
            {
                Orientation = Orientation.Horizontal,
                HorizontalAlignment = HorizontalAlignment.Right
            };
            Button retryBtn = CreatePillButton("돌아가기", false, false, delegate
            {
                if (_options.IsUninstall) ShowUninstallReadyPage();
                else ShowInstallReadyPage();
            });
            retryBtn.MinWidth = 96;
            retryBtn.Height = 40;
            retryBtn.Margin = new Thickness(0, 0, 10, 0);
            actions.Children.Add(retryBtn);

            Button closeBtn = CreatePillButton("닫기", true, false, delegate { Close(); });
            closeBtn.MinWidth = 88;
            closeBtn.Height = 40;
            actions.Children.Add(closeBtn);

            Grid.SetRow(actions, 1);
            layout.Children.Add(actions);
            _pageHost.Children.Add(layout);
        }

        private async void StartInstallFlow(bool desktopShortcut, bool startMenuShortcut, bool launchAfter)
        {
            _isBusy = true;
            try
            {
                await Task.Run(delegate
                {
                    InstallerEngine.InstallSync(
                        _setupExePath,
                        _options.InstallDir,
                        desktopShortcut,
                        startMenuShortcut,
                        _options.WaitPid,
                        UpdateProgress);
                });

                _isBusy = false;
                if (_options.IsUpdate || launchAfter)
                {
                    InstallerEngine.LaunchInstalledApp(_options.InstallDir);
                    if (_options.IsUpdate)
                    {
                        Close();
                        return;
                    }
                }
                ShowCompletePage(
                    "설치가 완료되었습니다",
                    "설치 위치: " + _options.InstallDir,
                    !launchAfter);
            }
            catch (Exception ex)
            {
                _isBusy = false;
                ShowErrorPage(ex.Message);
            }
        }

        private async void StartUninstallFlow(bool wipeUserData)
        {
            _isBusy = true;
            try
            {
                await Task.Run(delegate
                {
                    InstallerEngine.UninstallSync(_options.InstallDir, wipeUserData, UpdateProgress);
                });
                _isBusy = false;
                ShowCompletePage(
                    "제거가 완료되었습니다",
                    wipeUserData
                        ? "HentaiChan 앱과 사용자 데이터가 모두 삭제되었습니다."
                        : "HentaiChan 앱이 제거되었습니다. 사용자 데이터는 유지되었습니다.",
                    false);
            }
            catch (Exception ex)
            {
                _isBusy = false;
                ShowErrorPage(ex.Message);
            }
        }

        private void UpdateProgress(double value, string message)
        {
            double clamped = Math.Max(0.0, Math.Min(1.0, value));
            Dispatcher.BeginInvoke(new Action(delegate
            {
                if (_progressStatus != null) _progressStatus.Text = message;
                if (_progressPercent != null) _progressPercent.Text = string.Format("{0}%", (int)Math.Round(clamped * 100.0));
                if (_progressTrack != null && _progressFill != null)
                {
                    double trackWidth = _progressTrack.ActualWidth > 0 ? _progressTrack.ActualWidth : 370.0;
                    _progressFill.Width = Math.Max(14.0, trackWidth * clamped);
                }
            }));
        }

        private void HandleBrowseDirectory()
        {
            using (Forms.FolderBrowserDialog dialog = new Forms.FolderBrowserDialog())
            {
                dialog.Description = "HentaiChan을 설치할 폴더를 선택하세요.";
                dialog.ShowNewFolderButton = true;
                if (Directory.Exists(_pathTextBox.Text))
                {
                    dialog.SelectedPath = _pathTextBox.Text;
                }
                if (dialog.ShowDialog() == Forms.DialogResult.OK && !string.IsNullOrWhiteSpace(dialog.SelectedPath))
                {
                    string selected = dialog.SelectedPath.TrimEnd('\\');
                    if (!selected.EndsWith("HentaiChan", StringComparison.OrdinalIgnoreCase))
                    {
                        selected = System.IO.Path.Combine(selected, "HentaiChan");
                    }
                    _pathTextBox.Text = selected;
                }
            }
        }

        private void HandleWindowDrag(object sender, MouseButtonEventArgs e)
        {
            if (e.ChangedButton == MouseButton.Left)
            {
                try { DragMove(); } catch { }
            }
        }

        private Button CreateCaptionButton(string symbol, bool isClose, Action onClick)
        {
            Button btn = new Button
            {
                Content = symbol,
                Width = 42,
                Height = 36,
                FontSize = isClose ? 12 : 11,
                Foreground = _palette.TextSecondary,
                Background = Brushes.Transparent,
                BorderThickness = new Thickness(0),
                Cursor = Cursors.Hand,
                VerticalAlignment = VerticalAlignment.Top
            };

            ControlTemplate tpl = new ControlTemplate(typeof(Button));
            FrameworkElementFactory border = new FrameworkElementFactory(typeof(Border));
            border.Name = "bd";
            border.SetValue(Border.BackgroundProperty, Brushes.Transparent);
            border.SetValue(Border.CornerRadiusProperty, isClose ? new CornerRadius(0, 19, 0, 0) : new CornerRadius(0));

            FrameworkElementFactory presenter = new FrameworkElementFactory(typeof(ContentPresenter));
            presenter.SetValue(FrameworkElement.HorizontalAlignmentProperty, HorizontalAlignment.Center);
            presenter.SetValue(FrameworkElement.VerticalAlignmentProperty, VerticalAlignment.Center);
            border.AppendChild(presenter);
            tpl.VisualTree = border;

            Trigger hover = new Trigger { Property = UIElement.IsMouseOverProperty, Value = true };
            hover.Setters.Add(new Setter(Border.BackgroundProperty, isClose ? BrushFromHex("#C42B1C") : _palette.CaptionHover, "bd"));
            if (isClose)
            {
                hover.Setters.Add(new Setter(Control.ForegroundProperty, Brushes.White));
            }
            tpl.Triggers.Add(hover);

            btn.Template = tpl;
            btn.Click += delegate { onClick(); };
            return btn;
        }

        private Button CreatePillButton(string text, bool isPrimary, bool isDanger, Action onClick)
        {
            SolidColorBrush bg = isDanger ? _palette.DangerBg : (isPrimary ? _palette.PrimaryBg : _palette.SecondaryBg);
            SolidColorBrush hoverBg = isDanger ? _palette.DangerHoverBg : (isPrimary ? _palette.PrimaryHoverBg : _palette.SecondaryHoverBg);
            SolidColorBrush fg = isDanger ? _palette.DangerFg : (isPrimary ? _palette.PrimaryFg : _palette.SecondaryFg);

            Button btn = new Button
            {
                Content = text,
                FontSize = 13,
                FontWeight = FontWeights.SemiBold,
                Foreground = fg,
                Background = bg,
                Padding = new Thickness(18, 8, 18, 8),
                Cursor = Cursors.Hand
            };

            ControlTemplate tpl = new ControlTemplate(typeof(Button));
            FrameworkElementFactory border = new FrameworkElementFactory(typeof(Border));
            border.Name = "pill";
            border.SetValue(Border.BackgroundProperty, bg);
            border.SetValue(Border.CornerRadiusProperty, new CornerRadius(20));
            border.SetValue(Border.PaddingProperty, new Thickness(18, 8, 18, 8));

            FrameworkElementFactory presenter = new FrameworkElementFactory(typeof(ContentPresenter));
            presenter.SetValue(FrameworkElement.HorizontalAlignmentProperty, HorizontalAlignment.Center);
            presenter.SetValue(FrameworkElement.VerticalAlignmentProperty, VerticalAlignment.Center);
            border.AppendChild(presenter);
            tpl.VisualTree = border;

            Trigger hover = new Trigger { Property = UIElement.IsMouseOverProperty, Value = true };
            hover.Setters.Add(new Setter(Border.BackgroundProperty, hoverBg, "pill"));
            tpl.Triggers.Add(hover);

            btn.Template = tpl;
            btn.Click += delegate { onClick(); };
            return btn;
        }

        private CheckBox CreateStyledCheckBox(string label, bool isChecked)
        {
            CheckBox cb = new CheckBox
            {
                Content = label,
                IsChecked = isChecked,
                Foreground = _palette.TextPrimary,
                FontSize = 13,
                Margin = new Thickness(0, 0, 0, 12),
                Cursor = Cursors.Hand
            };

            ControlTemplate tpl = new ControlTemplate(typeof(CheckBox));
            FrameworkElementFactory row = new FrameworkElementFactory(typeof(StackPanel));
            row.SetValue(StackPanel.OrientationProperty, Orientation.Horizontal);
            row.SetValue(Panel.BackgroundProperty, Brushes.Transparent);

            FrameworkElementFactory box = new FrameworkElementFactory(typeof(Border));
            box.Name = "box";
            box.SetValue(FrameworkElement.WidthProperty, 20.0);
            box.SetValue(FrameworkElement.HeightProperty, 20.0);
            box.SetValue(Border.CornerRadiusProperty, new CornerRadius(6));
            box.SetValue(Border.BackgroundProperty, _palette.InputBg);
            box.SetValue(Border.BorderBrushProperty, _palette.InputBorder);
            box.SetValue(Border.BorderThicknessProperty, new Thickness(1.5));
            box.SetValue(FrameworkElement.VerticalAlignmentProperty, VerticalAlignment.Center);

            FrameworkElementFactory mark = new FrameworkElementFactory(typeof(TextBlock));
            mark.Name = "mark";
            mark.SetValue(TextBlock.TextProperty, "✓");
            mark.SetValue(TextBlock.FontSizeProperty, 12.5);
            mark.SetValue(TextBlock.FontWeightProperty, FontWeights.Bold);
            mark.SetValue(TextBlock.ForegroundProperty, _palette.PrimaryFg);
            mark.SetValue(FrameworkElement.HorizontalAlignmentProperty, HorizontalAlignment.Center);
            mark.SetValue(FrameworkElement.VerticalAlignmentProperty, VerticalAlignment.Center);
            mark.SetValue(UIElement.VisibilityProperty, Visibility.Collapsed);
            box.AppendChild(mark);

            FrameworkElementFactory content = new FrameworkElementFactory(typeof(ContentPresenter));
            content.SetValue(FrameworkElement.MarginProperty, new Thickness(10, 0, 0, 0));
            content.SetValue(FrameworkElement.VerticalAlignmentProperty, VerticalAlignment.Center);

            row.AppendChild(box);
            row.AppendChild(content);
            tpl.VisualTree = row;

            Trigger checkedTrigger = new Trigger { Property = System.Windows.Controls.Primitives.ToggleButton.IsCheckedProperty, Value = true };
            checkedTrigger.Setters.Add(new Setter(Border.BackgroundProperty, _palette.PrimaryBg, "box"));
            checkedTrigger.Setters.Add(new Setter(Border.BorderBrushProperty, _palette.PrimaryBg, "box"));
            checkedTrigger.Setters.Add(new Setter(UIElement.VisibilityProperty, Visibility.Visible, "mark"));
            tpl.Triggers.Add(checkedTrigger);

            cb.Template = tpl;
            return cb;
        }

        private static BitmapImage LoadEmbeddedIcon()
        {
            try
            {
                using (Stream stream = Assembly.GetExecutingAssembly().GetManifestResourceStream("HentaiChanInstaller.icon.png"))
                {
                    if (stream == null) return null;
                    BitmapImage bmp = new BitmapImage();
                    bmp.BeginInit();
                    bmp.CacheOption = BitmapCacheOption.OnLoad;
                    bmp.StreamSource = stream;
                    bmp.EndInit();
                    bmp.Freeze();
                    return bmp;
                }
            }
            catch
            {
                return null;
            }
        }

        private static Palette CreatePalette(bool light)
        {
            if (light)
            {
                return new Palette
                {
                    CardBg = BrushFromHex("#FAF8FE"),
                    CardBorder = BrushFromHex("#DDD5EC"),
                    LeftBg = BrushFromHex("#EFE9FA"),
                    AccentCircleA = BrushFromHex("#E2D4FC"),
                    AccentCircleB = BrushFromHex("#D6EAD0"),
                    AccentCircleC = BrushFromHex("#F2DCE2"),
                    BadgeBg = BrushFromHex("#E0D2FB"),
                    BadgeFg = BrushFromHex("#381E72"),
                    ChipBg = BrushFromHex("#F8F5FD"),
                    ChipFg = BrushFromHex("#433C52"),
                    TextPrimary = BrushFromHex("#1D1B20"),
                    TextSecondary = BrushFromHex("#5C5568"),
                    InputBg = BrushFromHex("#F1ECF9"),
                    InputBorder = BrushFromHex("#D4CBE6"),
                    PrimaryBg = BrushFromHex("#4F378B"),
                    PrimaryHoverBg = BrushFromHex("#5F44A3"),
                    PrimaryFg = BrushFromHex("#FFFFFF"),
                    SecondaryBg = BrushFromHex("#E8E1F4"),
                    SecondaryHoverBg = BrushFromHex("#DCD3EE"),
                    SecondaryFg = BrushFromHex("#2A223B"),
                    DangerBg = BrushFromHex("#BA1A1A"),
                    DangerHoverBg = BrushFromHex("#D02828"),
                    DangerFg = BrushFromHex("#FFFFFF"),
                    ProgressTrack = BrushFromHex("#E5DDF4"),
                    SuccessBg = BrushFromHex("#D6EAD0"),
                    SuccessFg = BrushFromHex("#1E4620"),
                    CaptionHover = BrushFromHex("#E6DFF2")
                };
            }

            return new Palette
            {
                CardBg = BrushFromHex("#131316"),
                CardBorder = BrushFromHex("#2D2B36"),
                LeftBg = BrushFromHex("#1B1826"),
                AccentCircleA = BrushFromHex("#2B2344"),
                AccentCircleB = BrushFromHex("#1C2C20"),
                AccentCircleC = BrushFromHex("#301F2A"),
                BadgeBg = BrushFromHex("#342856"),
                BadgeFg = BrushFromHex("#EADDFF"),
                ChipBg = BrushFromHex("#242034"),
                ChipFg = BrushFromHex("#D7D1E4"),
                TextPrimary = BrushFromHex("#F2EFF7"),
                TextSecondary = BrushFromHex("#A7A1B5"),
                InputBg = BrushFromHex("#1E1C26"),
                InputBorder = BrushFromHex("#363245"),
                PrimaryBg = BrushFromHex("#D0BCFF"),
                PrimaryHoverBg = BrushFromHex("#DFD0FF"),
                PrimaryFg = BrushFromHex("#381E72"),
                SecondaryBg = BrushFromHex("#252330"),
                SecondaryHoverBg = BrushFromHex("#312E40"),
                SecondaryFg = BrushFromHex("#E6E1EC"),
                DangerBg = BrushFromHex("#F2B8B5"),
                DangerHoverBg = BrushFromHex("#F7CAC7"),
                DangerFg = BrushFromHex("#601410"),
                ProgressTrack = BrushFromHex("#2A2736"),
                SuccessBg = BrushFromHex("#213B26"),
                SuccessFg = BrushFromHex("#B5E5BE"),
                CaptionHover = BrushFromHex("#272533")
            };
        }

        private static SolidColorBrush BrushFromHex(string hex)
        {
            Color color = (Color)ColorConverter.ConvertFromString(hex);
            SolidColorBrush brush = new SolidColorBrush(color);
            brush.Freeze();
            return brush;
        }
    }
}
