# 1.3.3

in progress

- Added possibility to pass the purchase date when creating or modifying a bike equipment
- Added possibility to pass the reference number when creating or modifying a bike equipment
- Fixed an error appearing when accessing the bike details page if the bike had defined maintenance plans

# 1.3.2

2026-12-07

- Fixed some minor reliability issues spotted by SonarQube
- Explicitly set the default time zone to UTC for the JVM, to avoid issues with date/time handling in different
  environments
- Upgraded Spring Boot to version 4.2.0
- Upgraded MariaDB to version 13.1.2
- Upgraded MariaDB client to version 4.0.0
- Upgraded Java JWT library to version 4.6.2
- Upgraded Firebase admin SDK to version 9.12.0

# 1.3.1

2026-10-23

- Added option to reorder the motorbike equipment list
- Fixed deletion of a motorbike used for a lap record, the lap record is kept without the motorbike
- Fixed deletion of a member having lap records, the lap records are deleted along with the member
- Fixed deletion of a member who created or modified an event or a news item, the author reference is cleared
- Delete the motorbike related data (maintenances, maintenance plan, equipments, event participations bike) through
  JPA cascades and database constraints instead of manual queries

# 1.3.0

2026-10-16

- Added ability to manage motorcycle maintenance plans
- Added ability to enter the motorcycle equipment details
- Added possibility to add a comment for an event participation
- Improved performance in retrieving member data
- Fixed time zone issue when sending event notifications
- Added Maven Versions plugin

# 1.2.3

2026-09-29

- Expose metrics through Prometheus to monitor GraphQL API
- Updated MariaDB to version 12.3.3

# 1.2.2

2026-09-02

- Added possibility to define sessions for track events (number of sessions and duration)
- Do not count non-validated users in the club statistics card
- Upgraded Spring Boot to version 4.1.1
- Upgraded MariaDB Java client to version 3.5.10
- Upgraded Java JWT library to version 4.6.0
- Upgraded Firebase Admin SDK to version 9.10.0

# 1.2.1

2026-08-10

- Handle multiple versions of a track (different layout, reverse mode, etc.)
- Upgraded JaCoCo Maven plugin to version 0.8.15
- Upgraded Maven Surefire plugin to version 3.5.6
- Upgraded Maven Failsafe plugin to version 3.5.6

# 1.2.0

2026-07-25

- Link the account verification to the user device
- Added possibility to list trusted devices and revoke a device
- Allow to set the lap record details when creating or updating a track

# 1.1.1

2026-07-06

- Handle guest accounts (can view all content like members but in read-only)
- Upgraded Spring Boot to version 4.1.0

# 1.1.0

2026-06-12

- Added push notifications support for events reminders and publication of new news items
- Handle visibility settings for lap records
- Do not consider e-mail address when searching for members
- Upgraded Spring Boot to version 4.0.7

# 1.0.1

2026-05-26

- Fixed OTP generation that could produce less than 4 digits in some cases
- Fixed compilation issue and integration tests after Spring Boot 4.0.6 upgrade

# 1.0.0

2026-05-25

- Initial release