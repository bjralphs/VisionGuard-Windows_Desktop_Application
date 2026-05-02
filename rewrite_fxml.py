import sys, os
os.chdir(r"d:\Dev\OLD DEV\VisionGuard\VisionGuard-Windows_Desktop_Application")

f = r"src\main\resources\com\example\eye_reminder_system\StatusMenu.fxml"
c = open(f, encoding="utf-8").read()
idx = c.index("<AnchorPane prefHeight")
header = c[:idx]

new_body = """\
<AnchorPane prefHeight="660.0" prefWidth="560.0"
            style="-fx-background-color: #e7eef5;"
            xmlns="http://javafx.com/javafx/21"
            xmlns:fx="http://javafx.com/fxml/1"
            fx:controller="com.example.eye_reminder_system.StatusMenuController">
   <children>

      <!-- TOP HEADER BAR -->
      <HBox layoutX="0.0" layoutY="0.0" prefWidth="560.0" prefHeight="52.0"
            alignment="CENTER_LEFT" spacing="8.0"
            style="-fx-background-color: #2b4f72; -fx-padding: 6 10 6 10;">
         <ImageView cache="true" fitHeight="36.0" fitWidth="36.0"
                    pickOnBounds="true" preserveRatio="true">
            <image><Image url="@icon-80.png" /></image>
         </ImageView>
         <Label text="VisionGuard"
                style="-fx-font-weight: bold; -fx-font-size: 16; -fx-text-fill: white;" />
         <Label text="v1.0"
                style="-fx-font-size: 11; -fx-text-fill: #aed8ff;" />
         <HBox HBox.hgrow="ALWAYS" />
         <Label text="Status:"
                style="-fx-font-size: 14; -fx-text-fill: white;" />
         <Text fx:id="toggleText" accessibleText="Reminder status"
               strokeType="OUTSIDE" strokeWidth="0.0"
               text="Active" style="-fx-font-size: 14;">
            <font><Font size="14.0" /></font>
         </Text>
         <Label text=" - " style="-fx-font-size: 14; -fx-text-fill: #aed8ff;" />
         <Text fx:id="timeText" accessibleText="Time until next reminder"
               strokeType="OUTSIDE" strokeWidth="0.0" text="--"
               style="-fx-fill: white;" wrappingWidth="160.0">
            <font><Font size="13.0" /></font>
         </Text>
         <HBox HBox.hgrow="ALWAYS" />
         <Hyperlink fx:id="githubLink"
                    ellipsisString="https://github.com/bjralphs/VisionGuard_Windows.Desktop.Application"
                    onAction="#openLink" text="github" underline="true" visited="true"
                    style="-fx-text-fill: #aed8ff; -fx-font-size: 11;">
            <tooltip><Tooltip showDelay="500ms" showDuration="3s" text="Visit Source Code" /></tooltip>
         </Hyperlink>
         <Button accessibleText="End Program" mnemonicParsing="false"
                 onAction="#terminateProgram" text="End Program"
                 style="-fx-font-size: 11;">
            <tooltip><Tooltip showDelay="500ms" showDuration="3s" text="Terminate Program" /></tooltip>
         </Button>
      </HBox>

      <!-- SCROLLABLE SECTIONS -->
      <ScrollPane layoutX="0.0" layoutY="52.0" prefHeight="608.0" prefWidth="560.0"
                  fitToWidth="true" hbarPolicy="NEVER"
                  style="-fx-background-color: transparent; -fx-background: transparent;">
         <content>
            <VBox spacing="2.0" style="-fx-padding: 4 4 8 4;">

               <!-- EYE BREAK -->
               <TitledPane fx:id="eyeBreakSection" animated="false" expanded="true"
                           text="Eye Break">
                  <content>
                     <VBox spacing="8.0" style="-fx-padding: 8 6 8 6;">
                        <CheckBox fx:id="silentNotificationsCheckBox"
                                  accessibleText="Deliver silent notifications, disables sound"
                                  mnemonicParsing="false"
                                  text="Deliver Silent Notifications">
                           <tooltip><Tooltip showDelay="500ms" showDuration="3s"
                                            text="Disable Sound from Notifications" /></tooltip>
                        </CheckBox>
                        <GridPane hgap="8.0" vgap="4.0">
                           <columnConstraints>
                              <ColumnConstraints minWidth="130.0" prefWidth="130.0"
                                                halignment="RIGHT" />
                              <ColumnConstraints hgrow="ALWAYS" />
                           </columnConstraints>
                           <Label text="Notification sound:"
                                  GridPane.columnIndex="0" GridPane.rowIndex="0" />
                           <HBox spacing="4.0" alignment="CENTER_LEFT"
                                 GridPane.columnIndex="1" GridPane.rowIndex="0">
                              <TextField fx:id="soundPathField"
                                         accessibleText="Path to custom notification sound file"
                                         editable="false" prefWidth="130.0"
                                         promptText="Default (bundled)" />
                              <Button accessibleText="Browse for a WAV sound file"
                                      mnemonicParsing="false"
                                      onAction="#handleChooseSound" text="Browse...">
                                 <tooltip><Tooltip showDelay="500ms"
                                                  text="Choose a custom .wav notification sound" /></tooltip>
                              </Button>
                              <Button accessibleText="Preview notification sound"
                                      mnemonicParsing="false"
                                      onAction="#handlePreviewSound" text="Preview" />
                              <Button accessibleText="Reset sound to default"
                                      mnemonicParsing="false"
                                      onAction="#handleClearSound" text="Reset" />
                           </HBox>
                        </GridPane>
                        <GridPane hgap="8.0" vgap="6.0">
                           <columnConstraints>
                              <ColumnConstraints minWidth="130.0" prefWidth="130.0"
                                                halignment="RIGHT" />
                              <ColumnConstraints hgrow="ALWAYS" />
                           </columnConstraints>
                           <Label text="Reminder interval:"
                                  GridPane.columnIndex="0" GridPane.rowIndex="0" />
                           <HBox spacing="4.0" alignment="CENTER_LEFT"
                                 GridPane.columnIndex="1" GridPane.rowIndex="0">
                              <Spinner fx:id="intervalSpinner"
                                       accessibleText="Reminder interval in minutes"
                                       prefWidth="82.0" />
                              <Label text="min" />
                           </HBox>
                           <Label text="Snooze for:"
                                  GridPane.columnIndex="0" GridPane.rowIndex="1" />
                           <HBox spacing="4.0" alignment="CENTER_LEFT"
                                 GridPane.columnIndex="1" GridPane.rowIndex="1">
                              <TextField fx:id="customSnoozeField"
                                         accessibleText="Custom snooze duration in minutes"
                                         prefWidth="60.0" promptText="min" />
                              <Label text="min" />
                              <Button accessibleText="Apply custom snooze"
                                      mnemonicParsing="false"
                                      onAction="#handleCustomSnooze" text="Snooze" />
                           </HBox>
                           <Label text="Reminders today:"
                                  GridPane.columnIndex="0" GridPane.rowIndex="2" />
                           <Text fx:id="reminderCountText"
                                 accessibleText="Reminder count today"
                                 strokeType="OUTSIDE" strokeWidth="0.0" text="0"
                                 GridPane.columnIndex="1" GridPane.rowIndex="2">
                              <font><Font size="13.0" /></font>
                           </Text>
                        </GridPane>
                     </VBox>
                  </content>
               </TitledPane>

               <!-- STAND-UP REMINDERS -->
               <TitledPane fx:id="standUpSection" animated="false" expanded="true"
                           text="Stand-Up Reminders">
                  <content>
                     <VBox spacing="8.0" style="-fx-padding: 8 6 8 6;">
                        <CheckBox fx:id="standUpEnabledCheckBox"
                                  accessibleText="Enable stand-up and movement reminders"
                                  mnemonicParsing="false"
                                  text="Enable stand-up reminders">
                           <tooltip><Tooltip showDelay="500ms"
                                            text="Remind you to get up and move at a regular interval" /></tooltip>
                        </CheckBox>
                        <GridPane hgap="8.0" vgap="6.0">
                           <columnConstraints>
                              <ColumnConstraints minWidth="130.0" prefWidth="130.0"
                                                halignment="RIGHT" />
                              <ColumnConstraints hgrow="ALWAYS" />
                           </columnConstraints>
                           <Label text="Stand-up interval:"
                                  GridPane.columnIndex="0" GridPane.rowIndex="0" />
                           <HBox spacing="4.0" alignment="CENTER_LEFT"
                                 GridPane.columnIndex="1" GridPane.rowIndex="0">
                              <Spinner fx:id="standUpIntervalSpinner"
                                       accessibleText="Stand-up reminder interval in minutes"
                                       prefWidth="82.0" />
                              <Label text="min" />
                           </HBox>
                           <Label text="Stand-ups today:"
                                  GridPane.columnIndex="0" GridPane.rowIndex="1" />
                           <Text fx:id="standUpCountText"
                                 accessibleText="Stand-up reminder count today"
                                 strokeType="OUTSIDE" strokeWidth="0.0" text="0"
                                 GridPane.columnIndex="1" GridPane.rowIndex="1">
                              <font><Font size="13.0" /></font>
                           </Text>
                           <Label text="Stand-up sound:"
                                  GridPane.columnIndex="0" GridPane.rowIndex="2" />
                           <HBox spacing="4.0" alignment="CENTER_LEFT"
                                 GridPane.columnIndex="1" GridPane.rowIndex="2">
                              <TextField fx:id="standUpSoundPathField"
                                         accessibleText="Path to custom stand-up reminder sound"
                                         editable="false" prefWidth="115.0"
                                         promptText="Default (bundled)" />
                              <Button accessibleText="Browse for a WAV stand-up sound file"
                                      mnemonicParsing="false"
                                      onAction="#handleChooseStandUpSound" text="Browse..." />
                              <Button accessibleText="Preview stand-up reminder sound"
                                      mnemonicParsing="false"
                                      onAction="#handlePreviewStandUpSound" text="Preview" />
                              <Button accessibleText="Reset stand-up sound to default"
                                      mnemonicParsing="false"
                                      onAction="#handleClearStandUpSound" text="Reset" />
                           </HBox>
                        </GridPane>
                     </VBox>
                  </content>
               </TitledPane>

               <!-- BEDTIME REMINDER -->
               <TitledPane fx:id="bedtimeSection" animated="false" expanded="false"
                           text="Bedtime Reminder">
                  <content>
                     <VBox spacing="8.0" style="-fx-padding: 8 6 8 6;">
                        <CheckBox fx:id="bedtimeEnabledCheckBox"
                                  accessibleText="Enable bedtime reminder 30 minutes before bedtime"
                                  mnemonicParsing="false"
                                  text="Enable bedtime reminder">
                           <tooltip><Tooltip showDelay="500ms"
                                            text="Shows a tray notification 30 minutes before your set bedtime" /></tooltip>
                        </CheckBox>
                        <GridPane hgap="8.0" vgap="4.0">
                           <columnConstraints>
                              <ColumnConstraints minWidth="130.0" prefWidth="130.0"
                                                halignment="RIGHT" />
                              <ColumnConstraints hgrow="ALWAYS" />
                           </columnConstraints>
                           <Label text="Bedtime (HH:mm):"
                                  GridPane.columnIndex="0" GridPane.rowIndex="0" />
                           <TextField fx:id="bedtimeField"
                                      accessibleText="Bedtime in HH:mm 24-hour format"
                                      prefWidth="80.0" promptText="22:30"
                                      GridPane.columnIndex="1" GridPane.rowIndex="0">
                              <tooltip><Tooltip showDelay="500ms"
                                               text="24-hour time, e.g. 22:30 for 10:30 PM" /></tooltip>
                           </TextField>
                        </GridPane>
                        <Label text="Notification fires 30 minutes before bedtime."
                               style="-fx-font-size: 11; -fx-text-fill: #555555;" />
                     </VBox>
                  </content>
               </TitledPane>

               <!-- SCREEN DIMMER -->
               <TitledPane fx:id="screenDimmerSection" animated="false" expanded="false"
                           text="Screen Dimmer">
                  <content>
                     <VBox spacing="8.0" style="-fx-padding: 8 6 8 6;">
                        <CheckBox fx:id="dimmerEnabledCheckBox"
                                  accessibleText="Enable adaptive screen dimmer"
                                  mnemonicParsing="false" text="Enable Screen Dimmer">
                           <tooltip><Tooltip showDelay="500ms"
                                            text="Dim and warm the screen based on time of day (like f.lux)" /></tooltip>
                        </CheckBox>
                        <GridPane hgap="8.0" vgap="6.0">
                           <columnConstraints>
                              <ColumnConstraints minWidth="130.0" prefWidth="130.0"
                                                halignment="RIGHT" />
                              <ColumnConstraints hgrow="ALWAYS" />
                           </columnConstraints>
                           <Label text="Brightness:"
                                  GridPane.columnIndex="0" GridPane.rowIndex="0" />
                           <Slider fx:id="brightnessSlider"
                                   accessibleText="Screen brightness (100=full, 0=darkest)"
                                   max="100" min="0" prefWidth="300.0"
                                   showTickMarks="true" majorTickUnit="25" value="100"
                                   GridPane.columnIndex="1" GridPane.rowIndex="0">
                              <tooltip><Tooltip showDelay="500ms"
                                               text="100 = no dimming; 0 = maximum dim" /></tooltip>
                           </Slider>
                           <Label text="Warmth:"
                                  GridPane.columnIndex="0" GridPane.rowIndex="1" />
                           <Slider fx:id="warmthSlider"
                                   accessibleText="Amber warmth of the overlay (0=neutral, 100=maximum)"
                                   max="100" min="0" prefWidth="300.0"
                                   showTickMarks="true" majorTickUnit="25" value="30"
                                   GridPane.columnIndex="1" GridPane.rowIndex="1">
                              <tooltip><Tooltip showDelay="500ms"
                                               text="0 = neutral dim; 100 = deep amber (night-mode)" /></tooltip>
                           </Slider>
                           <Label text="Schedule (HH:mm):"
                                  GridPane.columnIndex="0" GridPane.rowIndex="2" />
                           <HBox spacing="12.0" alignment="CENTER_LEFT"
                                 GridPane.columnIndex="1" GridPane.rowIndex="2">
                              <VBox spacing="2.0">
                                 <TextField fx:id="dimmerSunriseField"
                                            accessibleText="Sunrise time (start of Day phase)"
                                            prefWidth="70.0" promptText="06:00">
                                    <tooltip><Tooltip showDelay="500ms"
                                                     text="Start of Day phase (full brightness)" /></tooltip>
                                 </TextField>
                                 <Label text="Sunrise" style="-fx-font-size: 11;" />
                              </VBox>
                              <VBox spacing="2.0">
                                 <TextField fx:id="dimmerSunsetField"
                                            accessibleText="Sunset time (start of Evening phase)"
                                            prefWidth="70.0" promptText="20:00">
                                    <tooltip><Tooltip showDelay="500ms"
                                                     text="Start of Evening phase (slight warm dim)" /></tooltip>
                                 </TextField>
                                 <Label text="Sunset" style="-fx-font-size: 11;" />
                              </VBox>
                              <VBox spacing="2.0">
                                 <TextField fx:id="dimmerNightStartField"
                                            accessibleText="Night start time (maximum warm dim)"
                                            prefWidth="70.0" promptText="22:00">
                                    <tooltip><Tooltip showDelay="500ms"
                                                     text="Start of Night phase (maximum amber dim)" /></tooltip>
                                 </TextField>
                                 <Label text="Night" style="-fx-font-size: 11;" />
                              </VBox>
                           </HBox>
                           <Label text="Transition:"
                                  GridPane.columnIndex="0" GridPane.rowIndex="3" />
                           <ComboBox fx:id="transitionSpeedComboBox"
                                     accessibleText="Overlay transition speed"
                                     prefWidth="180.0"
                                     GridPane.columnIndex="1" GridPane.rowIndex="3">
                              <tooltip><Tooltip showDelay="500ms"
                                               text="How quickly the overlay colour transitions between phases" /></tooltip>
                           </ComboBox>
                        </GridPane>
                        <CheckBox fx:id="dimmerHotkeysCheckBox"
                                  accessibleText="Enable global keyboard shortcuts for the screen dimmer"
                                  mnemonicParsing="false"
                                  text="Enable hotkeys  (Alt+PgUp/Dn - Alt+Shift+PgUp/Dn - Alt+End)">
                           <tooltip><Tooltip showDelay="500ms"
                                            text="Alt+PgUp/PgDn: brightness - Alt+Shift+PgUp/Dn: warmth - Alt+End: toggle on/off" /></tooltip>
                        </CheckBox>
                        <CheckBox fx:id="dimmerSoftwareCursorCheckBox"
                                  accessibleText="Force software cursor over overlay to fix white-cursor rendering"
                                  mnemonicParsing="false"
                                  text="Fix white cursor on overlay">
                           <tooltip><Tooltip showDelay="500ms"
                                            text="Forces a software cursor over the dimmer overlay so the pointer stays visible" /></tooltip>
                        </CheckBox>
                     </VBox>
                  </content>
               </TitledPane>

               <!-- FOCUS MODE -->
               <TitledPane fx:id="focusModeSection" animated="false" expanded="false"
                           text="Focus Mode">
                  <content>
                     <VBox spacing="8.0" style="-fx-padding: 8 6 8 6;">
                        <GridPane hgap="8.0" vgap="6.0">
                           <columnConstraints>
                              <ColumnConstraints minWidth="130.0" prefWidth="130.0"
                                                halignment="RIGHT" />
                              <ColumnConstraints hgrow="ALWAYS" />
                           </columnConstraints>
                           <Label text="Status:"
                                  GridPane.columnIndex="0" GridPane.rowIndex="0" />
                           <Text fx:id="focusStateText"
                                 accessibleText="Current focus session state and remaining time"
                                 strokeType="OUTSIDE" strokeWidth="0.0" text="Idle"
                                 GridPane.columnIndex="1" GridPane.rowIndex="0">
                              <font><Font size="13.0" /></font>
                           </Text>
                           <Label text="Work duration:"
                                  GridPane.columnIndex="0" GridPane.rowIndex="1" />
                           <HBox spacing="4.0" alignment="CENTER_LEFT"
                                 GridPane.columnIndex="1" GridPane.rowIndex="1">
                              <Spinner fx:id="focusWorkSpinner"
                                       accessibleText="Work block duration in minutes"
                                       prefWidth="72.0" />
                              <Label text="min" />
                           </HBox>
                           <Label text="Break duration:"
                                  GridPane.columnIndex="0" GridPane.rowIndex="2" />
                           <HBox spacing="4.0" alignment="CENTER_LEFT"
                                 GridPane.columnIndex="1" GridPane.rowIndex="2">
                              <Spinner fx:id="focusBreakSpinner"
                                       accessibleText="Break duration in minutes"
                                       prefWidth="72.0" />
                              <Label text="min" />
                           </HBox>
                        </GridPane>
                        <Button fx:id="focusToggleButton"
                                accessibleText="Start or stop the focus session"
                                mnemonicParsing="false" onAction="#handleFocusToggle"
                                text="Start Focus Session">
                           <tooltip><Tooltip showDelay="500ms"
                                            text="Start a Pomodoro-style work/break session" /></tooltip>
                        </Button>
                        <Text fx:id="focusBlocksText"
                              accessibleText="Number of focus blocks completed today"
                              strokeType="OUTSIDE" strokeWidth="0.0"
                              text="Focus blocks today: 0">
                           <font><Font size="13.0" /></font>
                        </Text>
                     </VBox>
                  </content>
               </TitledPane>

               <!-- APP SETTINGS -->
               <TitledPane fx:id="profilesSection" animated="false" expanded="false"
                           text="App Settings">
                  <content>
                     <VBox spacing="8.0" style="-fx-padding: 8 6 8 6;">
                        <GridPane hgap="8.0" vgap="6.0">
                           <columnConstraints>
                              <ColumnConstraints minWidth="130.0" prefWidth="130.0"
                                                halignment="RIGHT" />
                              <ColumnConstraints hgrow="ALWAYS" />
                           </columnConstraints>
                           <Label text="Profile:"
                                  GridPane.columnIndex="0" GridPane.rowIndex="0" />
                           <HBox spacing="4.0" alignment="CENTER_LEFT"
                                 GridPane.columnIndex="1" GridPane.rowIndex="0">
                              <ComboBox fx:id="profileComboBox"
                                        accessibleText="Select settings profile"
                                        prefWidth="130.0" />
                              <Button accessibleText="Save settings to selected profile"
                                      mnemonicParsing="false"
                                      onAction="#handleSaveProfile" text="Save">
                                 <tooltip><Tooltip showDelay="500ms"
                                                  text="Save current settings to this profile" /></tooltip>
                              </Button>
                              <Button accessibleText="Delete selected profile"
                                      mnemonicParsing="false"
                                      onAction="#handleDeleteProfile" text="Delete">
                                 <tooltip><Tooltip showDelay="500ms"
                                                  text="Delete this profile (Default cannot be deleted)" /></tooltip>
                              </Button>
                           </HBox>
                           <Label text="New profile:"
                                  GridPane.columnIndex="0" GridPane.rowIndex="1" />
                           <HBox spacing="4.0" alignment="CENTER_LEFT"
                                 GridPane.columnIndex="1" GridPane.rowIndex="1">
                              <TextField fx:id="newProfileNameField"
                                         accessibleText="New profile name"
                                         prefWidth="120.0" promptText="name" />
                              <Button accessibleText="Create new profile with entered name"
                                      mnemonicParsing="false"
                                      onAction="#handleCreateProfile" text="Create" />
                           </HBox>
                        </GridPane>
                        <HBox spacing="8.0" alignment="CENTER_LEFT">
                           <Button accessibleText="Export all settings to an XML file"
                                   mnemonicParsing="false"
                                   onAction="#handleExportSettings" text="Export Settings">
                              <tooltip><Tooltip showDelay="500ms"
                                               text="Save all settings to an XML file" /></tooltip>
                           </Button>
                           <Button accessibleText="Import settings from an XML file"
                                   mnemonicParsing="false"
                                   onAction="#handleImportSettings" text="Import Settings">
                              <tooltip><Tooltip showDelay="500ms"
                                               text="Restore settings from an XML file" /></tooltip>
                           </Button>
                        </HBox>
                        <CheckBox fx:id="startupCheckBox"
                                  accessibleText="Launch VisionGuard when Windows starts"
                                  mnemonicParsing="false" text="Launch at startup">
                           <tooltip><Tooltip showDelay="500ms" showDuration="3s"
                                            text="Register VisionGuard to start with Windows" /></tooltip>
                        </CheckBox>
                        <CheckBox fx:id="autoUpdateCheckBox"
                                  accessibleText="Check for updates automatically on startup"
                                  mnemonicParsing="false"
                                  text="Check for updates on startup">
                           <tooltip><Tooltip showDelay="500ms"
                                            text="When enabled, VisionGuard contacts GitHub on each launch to check for a newer release" /></tooltip>
                        </CheckBox>
                        <Button accessibleText="View 7-day wellness history"
                                mnemonicParsing="false"
                                onAction="#handleViewHistory" text="View Wellness History">
                           <tooltip><Tooltip showDelay="500ms"
                                            text="Open the 7-day wellness history report" /></tooltip>
                        </Button>
                     </VBox>
                  </content>
               </TitledPane>

            </VBox>
         </content>
      </ScrollPane>

   </children>
</AnchorPane>
"""

result = header + new_body
open(f, "w", encoding="utf-8").write(result)
lines = result.count("\n")
print(f"Done. {lines} lines written.")
