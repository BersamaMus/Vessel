#include "VideoModels.h"

#include "VideoLibrary.h"

#include <QCollator>
#include <QDate>
#include <QDir>
#include <QLocale>
#include <QMap>
#include <QQmlEngine>
#include <QUrl>

namespace {

QString remainingText(double position, double duration)
{
    const int minutes = qRound((duration - position) / 60.0);
    if (minutes < 1)
        return QObject::tr("Less than a minute left");
    if (minutes < 60)
        return QObject::tr("%1 min left").arg(minutes);
    return QObject::tr("%1 h %2 min left").arg(minutes / 60).arg(minutes % 60);
}

// The filter buckets a video falls in (see VideoQuery); "" when not known.
QString lengthOf(const VideoInfo &v)
{
    if (v.duration <= 0)
        return {};
    return v.duration < 5 * 60 ? QStringLiteral("short") : v.duration < 30 * 60 ? QStringLiteral("medium")
         : v.duration < 90 * 60 ? QStringLiteral("long") : QStringLiteral("feature");
}

QString progressOf(const VideoInfo &v)
{
    if (v.finished)
        return QStringLiteral("watched");
    return v.watchedAt > 0 && v.position >= kMinProgress ? QStringLiteral("started") : QStringLiteral("unwatched");
}

QString resolutionOf(const VideoInfo &v)
{
    // By width as well, so a widescreen film (1920 x 800) still counts as 1080p.
    const int w = v.width, h = v.height;
    if (w <= 0 || h <= 0)
        return {};
    return w >= 3200 || h >= 2000 ? QStringLiteral("4k") : w >= 2400 || h >= 1400 ? QStringLiteral("1440")
         : w >= 1800 || h >= 1000 ? QStringLiteral("1080") : w >= 1200 || h >= 700 ? QStringLiteral("720")
         : QStringLiteral("sd");
}

bool startsWord(const QString &key, const QString &text)
{
    return key.startsWith(text) || key.contains(QLatin1Char(' ') + text);
}

// How well a video matches search text (a searchKey), lowest first; -1 for no match.
// Best is the title starting with it, or one of its words doing so; then it anywhere
// in the title (ignoring spaces, so "spiderman" finds "Spider Man"); then each word
// somewhere in the title or its folders ("house season 2"), ranked by how many
// start a word of the title rather than only being in the folders.
int matchScore(const VideoInfo &v, const QString &query, const QString &compactQuery, const QStringList &words)
{
    if (startsWord(v.titleKey, query))
        return 0;
    if (v.titleKey.contains(query) || QString(v.titleKey).remove(QLatin1Char(' ')).contains(compactQuery))
        return 1;
    int points = 0;
    for (const QString &word : words) {
        if (startsWord(v.titleKey, word))
            points += 2;
        else if (v.titleKey.contains(word))
            points += 1;
        else if (!v.placeKey.contains(word))
            return -1;
    }
    return 1000 - points;
}

} // namespace

QString searchKey(const QString &text)
{
    // Compatibility decomposition splits "é" into "e" and an accent mark, which is dropped.
    const QString decomposed = QString(text).replace(QLatin1Char('&'), QLatin1String(" and "))
                                   .normalized(QString::NormalizationForm_KD).toLower();
    QString key;
    key.reserve(decomposed.size());
    bool space = true;   // no leading or doubled spaces
    for (const QChar c : decomposed) {
        if (c.category() == QChar::Mark_NonSpacing || c == QLatin1Char('\'') || c == QChar(0x2019))
            continue;
        if (c.isLetterOrNumber()) {
            key += c;
            space = false;
        } else if (!space) {
            key += QLatin1Char(' ');
            space = true;
        }
    }
    if (key.endsWith(QLatin1Char(' ')))
        key.chop(1);
    return key;
}

QString folderLabel(const QString &folder, const QString &rootName)
{
    if (folder.isEmpty())
        return rootName;
    // Nearest folder first ("Season 2 · House MD…"), as long names get cut off.
    const QStringList parts = folder.split(QLatin1Char('/'));
    return parts.size() == 1 ? parts.first() : parts.last() + QStringLiteral(" · ") + parts.first();
}

QString formatDateTime(const QDateTime &time)
{
    if (!time.isValid())
        return {};
    const QLocale locale = QLocale::system();
    const QDateTime local = time.toLocalTime();
    return locale.toString(local.date(), QStringLiteral("d MMM yyyy")) + QStringLiteral(", ")
         + locale.toString(local.time(), QLocale::ShortFormat);
}

QString formatTotalTime(double seconds)
{
    if (seconds <= 0)
        return {};
    const int minutes = qRound(seconds / 60.0);
    if (minutes < 1)
        return QObject::tr("Under a minute");
    if (minutes < 60)
        return QObject::tr("%1 min").arg(minutes);
    return minutes % 60 == 0 ? QObject::tr("%1 h").arg(minutes / 60)
                             : QObject::tr("%1 h %2 min").arg(minutes / 60).arg(minutes % 60);
}

QString formatDuration(double seconds)
{
    if (seconds <= 0)
        return {};
    const int total = qRound(seconds);
    const int h = total / 3600, m = (total / 60) % 60, s = total % 60;
    return h > 0 ? QStringLiteral("%1:%2:%3").arg(h).arg(m, 2, 10, QLatin1Char('0')).arg(s, 2, 10, QLatin1Char('0'))
                 : QStringLiteral("%1:%2").arg(m).arg(s, 2, 10, QLatin1Char('0'));
}

// ---------------------------------------------------------------------------
// VideoModel
// ---------------------------------------------------------------------------

VideoModel::VideoModel(VideoLibrary *library, Source source, QObject *parent)
    : QAbstractListModel(parent)
{
    attach(library, std::move(source));
}

VideoModel::VideoModel(QObject *parent)
    : QAbstractListModel(parent)
{
}

HistoryModel::HistoryModel(VideoLibrary *library, Source source, QObject *parent)
    : VideoModel(parent)
{
    attach(library, std::move(source));
}

QString HistoryModel::detailOf(const VideoInfo &video) const
{
    const QDate day = QDateTime::fromMSecsSinceEpoch(video.watchedAt).date();
    const QDate today = QDate::currentDate();
    if (day == today)
        return tr("Today");
    if (day == today.addDays(-1))
        return tr("Yesterday");
    const QLocale locale = QLocale::system();
    if (day > today.addDays(-7))
        return locale.dayName(day.dayOfWeek());   // "Monday"
    return locale.toString(day, day.year() == today.year() ? QStringLiteral("d MMMM") : QStringLiteral("d MMMM yyyy"));
}

void VideoModel::attach(VideoLibrary *library, Source source)
{
    m_library = library;
    m_source = std::move(source);
    connect(library, &VideoLibrary::videoChanged, this, &VideoModel::onVideoChanged);
    connect(library, &VideoLibrary::libraryReset, this, [this] { m_stale = true; });
    connect(library, &VideoLibrary::thumbnailsQueued, this, [this] {
        if (!m_rows.isEmpty())
            emit dataChanged(index(0), index(m_rows.size() - 1), {ThumbnailPendingRole});
    });
    refresh();
}

void VideoModel::refresh()
{
    if (!m_library || !m_source)
        return;
    QList<int> rows = m_source();
    const bool stale = std::exchange(m_stale, false);
    if (rows == m_rows) {
        // The same rows, but the library was rebuilt: what's at them may have changed (a
        // renamed video sorts into the same place).
        if (stale && !m_rows.isEmpty())
            emit dataChanged(index(0), index(int(m_rows.size()) - 1));
        return;
    }
    const bool countChanges = rows.size() != m_rows.size();
    beginResetModel();
    m_rows = std::move(rows);
    m_rowOf.clear();
    m_rowOf.reserve(m_rows.size());
    for (int row = 0; row < m_rows.size(); ++row)
        m_rowOf.insert(m_rows[row], row);
    endResetModel();
    if (countChanges)
        emit countChanged();
}

void VideoModel::onVideoChanged(int libraryIndex)
{
    const int row = m_rowOf.value(libraryIndex, -1);
    if (row >= 0)
        emit dataChanged(index(row), index(row));
}

int VideoModel::rowCount(const QModelIndex &parent) const
{
    return parent.isValid() ? 0 : m_rows.size();
}

QVariant VideoModel::data(const QModelIndex &index, int role) const
{
    if (!m_library || !index.isValid() || index.row() >= m_rows.size())
        return {};
    const int libraryIndex = m_rows[index.row()];
    const VideoInfo &v = m_library->video(libraryIndex);
    const bool started = v.watchedAt > 0 && v.duration > 0 && !v.finished;

    switch (role) {
    case PathRole:
        return v.path;
    case TitleRole:
        return v.title;
    case SubtitleRole:
        return m_library->locationOf(v);
    case ThumbnailRole:
        return m_library->thumbnailUrl(libraryIndex);
    case DurationRole:
        return v.duration;
    case DurationTextRole:
        return formatDuration(v.duration);
    case ProgressRole:
        return started ? qBound(0.0, v.position / v.duration, 1.0) : 0.0;
    case RemainingTextRole:
        return started ? remainingText(v.position, v.duration) : QString();
    case FinishedRole:
        return v.finished;
    case DetailRole:
        return detailOf(v);
    case ThumbnailPendingRole:
        return !v.hasThumbnail && m_library->thumbnailPending(v.path);
    case DateTextRole:
        return v.added.isValid() ? QLocale::system().toString(v.added.toLocalTime().date(), QStringLiteral("d MMM yyyy"))
                                 : QString();
    case FilePathRole:
        // A phone's "mtp://" path isn't a Windows one, so it keeps its own slashes.
        return v.phone ? v.path : QDir::toNativeSeparators(v.path);
    case TimeLeftRole:
        // One not started yet has all of it left.
        if (v.finished)
            return tr("Watched");
        return v.duration > 0 ? remainingText(started ? v.position : 0, v.duration) : QString();
    case SectionRole:
        return sectionOf(v);
    case ScrollLabelRole:
        return scrollLabelOf(v);
    default:
        return {};
    }
}

// The first letter of a name, as the scroller says it: "#" for a digit or a symbol.
static QString firstLetter(const QString &name)
{
    const QString first = name.left(1).toUpper();
    return first.isEmpty() || !first.at(0).isLetter() ? QStringLiteral("#") : first;
}

QString VideoModel::scrollLabelOf(const VideoInfo &video) const
{
    return firstLetter(video.title);
}

QVariantMap VideoModel::get(int row) const
{
    QVariantMap map;
    if (row < 0 || row >= m_rows.size())
        return map;
    const QModelIndex at = index(row);
    const QHash<int, QByteArray> roles = roleNames();
    for (auto it = roles.cbegin(); it != roles.cend(); ++it)
        map.insert(QString::fromLatin1(it.value()), data(at, it.key()));
    return map;
}

QHash<int, QByteArray> VideoModel::roleNames() const
{
    return {
        {PathRole, "path"},
        {TitleRole, "title"},
        {SubtitleRole, "subtitle"},
        {ThumbnailRole, "thumbnail"},
        {DurationRole, "duration"},
        {DurationTextRole, "durationText"},
        {ProgressRole, "progress"},
        {RemainingTextRole, "remainingText"},
        {FinishedRole, "finished"},
        {DetailRole, "detail"},
        {ThumbnailPendingRole, "thumbnailPending"},
        {DateTextRole, "dateText"},
        {FilePathRole, "filePath"},
        {TimeLeftRole, "timeLeft"},
        {SectionRole, "section"},
        {ScrollLabelRole, "scrollLabel"},
    };
}

QString VideoModel::pathAt(int row) const
{
    if (!m_library || row < 0 || row >= m_rows.size())
        return {};
    return m_library->video(m_rows[row]).path;
}

QStringList VideoModel::paths() const
{
    QStringList list;
    if (!m_library)
        return list;
    list.reserve(m_rows.size());
    for (int row : m_rows)
        list.append(m_library->video(row).path);
    return list;
}

int VideoModel::indexOf(const QString &path) const
{
    for (int row = 0; row < m_rows.size(); ++row)
        if (m_library && m_library->video(m_rows[row]).path == path)
            return row;
    return -1;
}

// ---------------------------------------------------------------------------
// VideoQuery
// ---------------------------------------------------------------------------

VideoQuery::VideoQuery(QObject *parent)
    : VideoModel(parent)
{
}

void VideoQuery::componentComplete()
{
    auto *library = qmlEngine(this)->singletonInstance<VideoLibrary *>("Vessel", "VideoLibrary");
    m_complete = true;
    attach(library, [this] { return find(); });
    library->track(this);
}

void VideoQuery::set(QString &member, const QString &value)
{
    if (member == value)
        return;
    member = value;
    emit queryChanged();
    update();
}

void VideoQuery::setSort(const QString &sort)
{
    set(m_sort, sort);
    // The rows may be the same, but what they show under the title isn't.
    if (rowCount() > 0)
        emit dataChanged(index(0), index(rowCount() - 1), {DetailRole, ScrollLabelRole});
}

void VideoQuery::setGroup(const QString &group)
{
    set(m_group, group);
    // The rows may be the same (all in one folder), but their headings aren't.
    if (rowCount() > 0)
        emit dataChanged(index(0), index(rowCount() - 1), {SectionRole});
}

void VideoQuery::update()
{
    if (m_complete)
        refresh();
}

void VideoQuery::setActive(bool active)
{
    if (m_active == active)
        return;
    m_active = active;
    emit queryChanged();
    update();
}

QList<int> VideoQuery::find()
{
    if (!m_active)
        return {};
    const VideoLibrary *lib = library();
    const QString prefix = m_folder.endsWith(QLatin1Char('/')) ? m_folder : m_folder + QLatin1Char('/');
    const QString query = searchKey(m_text);
    const QString compactQuery = QString(query).remove(QLatin1Char(' '));
    const QStringList words = query.split(QLatin1Char(' '), Qt::SkipEmptyParts);

    struct Hit
    {
        int index;
        int score;
    };
    QList<Hit> hits;
    QStringList types;
    for (int i = 0; i < lib->count(); ++i) {
        const VideoInfo &v = lib->video(i);
        const bool inScope = !m_folder.isEmpty() ? v.dir == m_folder || v.dir.startsWith(prefix)
                           : m_source == QLatin1String("drives") ? v.external && !v.phone
                           : m_source == QLatin1String("phones") ? v.phone
                                                                  : !v.external;
        if (!inScope)
            continue;
        if (!types.contains(v.type))
            types.append(v.type);
        if ((!m_type.isEmpty() && v.type != m_type)
            || (!m_length.isEmpty() && lengthOf(v) != m_length)
            || (!m_progress.isEmpty() && progressOf(v) != m_progress)
            || (!m_resolution.isEmpty() && resolutionOf(v) != m_resolution))
            continue;
        const int score = query.isEmpty() ? 0 : matchScore(v, query, compactQuery, words);
        if (score >= 0)
            hits.append({i, score});
    }

    types.sort();
    if (types != m_types) {
        m_types = types;
        emit typesChanged();
    }

    // Stable sorts, so ties stay in folder order.
    const auto by = [&](auto key) {
        std::stable_sort(hits.begin(), hits.end(), [&](const Hit &a, const Hit &b) {
            return key(lib->video(a.index)) > key(lib->video(b.index));
        });
    };
    if (m_sort == QLatin1String("name")) {
        // A long list uses the library's title order (made once per rebuild); a short one,
        // a folder of a few episodes, is quicker to sort by its own titles than to wait
        // for the whole library to be put in order.
        if (lib->hasTitleRanks() || hits.size() * 8 > lib->count()) {
            const QList<int> &rank = lib->titleRanks();
            std::sort(hits.begin(), hits.end(), [&](const Hit &a, const Hit &b) { return rank[a.index] < rank[b.index]; });
        } else {
            QCollator collator;
            collator.setNumericMode(true);
            collator.setCaseSensitivity(Qt::CaseInsensitive);
            std::stable_sort(hits.begin(), hits.end(), [&](const Hit &a, const Hit &b) {
                return collator.compare(lib->video(a.index).title, lib->video(b.index).title) < 0;
            });
        }
    } else if (m_sort == QLatin1String("added")) {
        by([](const VideoInfo &v) { return v.added; });
    } else if (m_sort == QLatin1String("watched")) {
        by([](const VideoInfo &v) { return v.watchedAt; });   // never watched (0) last
    } else if (m_sort == QLatin1String("year")) {
        by([](const VideoInfo &v) { return v.year; });        // unknown (0) last
    } else if (m_sort == QLatin1String("duration")) {
        by([](const VideoInfo &v) { return v.duration; });
    } else if (m_sort == QLatin1String("size")) {
        by([](const VideoInfo &v) { return v.size; });
    } else {   // relevance
        std::stable_sort(hits.begin(), hits.end(), [](const Hit &a, const Hit &b) { return a.score < b.score; });
    }

    // Grouped: each group together, in the order of the groups, keeping the sort inside
    // each. A rank per group, worked out once, keeps this quick for a long list.
    if (m_group == QLatin1String("date")) {
        const auto month = [&](const Hit &hit) {
            const QDate day = lib->video(hit.index).added.toLocalTime().date();
            return day.isValid() ? day.year() * 12 + day.month() : 0;   // unknown last
        };
        std::stable_sort(hits.begin(), hits.end(), [&](const Hit &a, const Hit &b) { return month(a) > month(b); });
    } else if (m_group == QLatin1String("folder")) {
        QStringList folders;
        QSet<QString> seen;
        for (const Hit &hit : std::as_const(hits)) {
            const QString &dir = lib->video(hit.index).dir;
            if (!seen.contains(dir)) {
                seen.insert(dir);
                folders.append(dir);
            }
        }
        QCollator collator;
        collator.setNumericMode(true);
        collator.setCaseSensitivity(Qt::CaseInsensitive);
        std::sort(folders.begin(), folders.end(), [&](const QString &a, const QString &b) { return collator.compare(a, b) < 0; });
        QHash<QString, int> rank;
        for (int i = 0; i < folders.size(); ++i)
            rank.insert(folders[i], i);
        std::stable_sort(hits.begin(), hits.end(), [&](const Hit &a, const Hit &b) {
            return rank.value(lib->video(a.index).dir) < rank.value(lib->video(b.index).dir);
        });
    }

    QList<int> rows;
    rows.reserve(hits.size());
    for (const Hit &hit : std::as_const(hits))
        rows.append(hit.index);
    return rows;
}

QString VideoQuery::sectionOf(const VideoInfo &v) const
{
    if (m_group == QLatin1String("date")) {
        const QDate day = v.added.toLocalTime().date();
        return day.isValid() ? QLocale::system().toString(day, QStringLiteral("MMMM yyyy")) : tr("Date unknown");
    }
    if (m_group == QLatin1String("folder"))
        return v.phone ? v.dir : QDir::toNativeSeparators(v.dir);
    return {};
}

QString VideoQuery::scrollLabelOf(const VideoInfo &v) const
{
    // What the list is in order of, at this video: the month for dates (as a phone's
    // gallery says), the first letter for names, and so on.
    const QLocale locale = QLocale::system();
    const auto month = [&](const QDateTime &time) {
        return time.isValid() ? locale.toString(time.toLocalTime().date(), QStringLiteral("MMMM yyyy")) : QString();
    };
    if (m_sort == QLatin1String("added"))
        return month(v.added);
    if (m_sort == QLatin1String("watched"))
        return v.watchedAt > 0 ? month(QDateTime::fromMSecsSinceEpoch(v.watchedAt)) : tr("Not watched");
    if (m_sort == QLatin1String("year"))
        return v.year > 0 ? QString::number(v.year) : tr("Year unknown");
    if (m_sort == QLatin1String("duration"))
        return formatTotalTime(v.duration);
    if (m_sort == QLatin1String("size"))
        return locale.formattedDataSize(v.size, 1, QLocale::DataSizeTraditionalFormat);
    if (m_sort == QLatin1String("name"))
        return firstLetter(v.title);
    return {};   // best match first: nothing to say
}

// ---------------------------------------------------------------------------
// VideoRows
// ---------------------------------------------------------------------------

VideoRows::VideoRows(QObject *parent)
    : QAbstractListModel(parent)
{
}

void VideoRows::setQuery(VideoQuery *query)
{
    if (m_query == query)
        return;
    if (m_query)
        disconnect(m_query, nullptr, this, nullptr);
    m_query = query;
    if (query) {
        connect(query, &QAbstractItemModel::modelReset, this, &VideoRows::rebuild);
        connect(query, &QAbstractItemModel::rowsInserted, this, &VideoRows::rebuild);
        connect(query, &QAbstractItemModel::rowsRemoved, this, &VideoRows::rebuild);
        connect(query, &QAbstractItemModel::layoutChanged, this, &VideoRows::rebuild);
        connect(query, &QAbstractItemModel::dataChanged, this, &VideoRows::onDataChanged);
    }
    emit queryChanged();
    rebuild();
}

void VideoRows::setColumns(int columns)
{
    columns = qMax(1, columns);
    if (m_columns == columns)
        return;
    m_columns = columns;
    emit columnsChanged();
    rebuild();
}

int VideoRows::rowOf(int video) const
{
    return video >= 0 && video < m_rowOf.size() ? m_rowOf[video] : -1;
}

void VideoRows::rebuild()
{
    QList<Row> rows;
    QStringList sections;
    QList<int> rowOf;
    const int count = m_query ? m_query->rowCount() : 0;
    sections.reserve(count);
    rowOf.reserve(count);
    for (int i = 0; i < count; ++i) {
        const QString section = m_query->data(m_query->index(i), VideoModel::SectionRole).toString();
        // A new row when this one is full, or the group changes.
        if (rows.isEmpty() || rows.last().count == m_columns || rows.last().section != section)
            rows.append({section, i, 0});
        ++rows.last().count;
        sections.append(section);
        rowOf.append(int(rows.size()) - 1);
    }
    beginResetModel();
    m_rows = std::move(rows);
    m_sections = std::move(sections);
    m_rowOf = std::move(rowOf);
    endResetModel();
}

void VideoRows::onDataChanged(const QModelIndex &top, const QModelIndex &bottom)
{
    if (!m_query || !top.isValid() || !bottom.isValid())
        return;
    const int last = qMin(bottom.row(), int(m_sections.size()) - 1);
    if (top.row() > last)
        return;
    // A video that now belongs under another heading (renamed, or the grouping changed)
    // moves the rows about; anything else (a thumbnail made) only needs its cards redone.
    for (int i = top.row(); i <= last; ++i) {
        if (m_query->data(m_query->index(i), VideoModel::SectionRole).toString() != m_sections[i]) {
            rebuild();
            return;
        }
    }
    ++m_revision;
    emit dataChanged(index(m_rowOf[top.row()]), index(m_rowOf[last]), {RevisionRole});
}

int VideoRows::rowCount(const QModelIndex &parent) const
{
    return parent.isValid() ? 0 : m_rows.size();
}

QVariant VideoRows::data(const QModelIndex &index, int role) const
{
    if (!index.isValid() || index.row() >= m_rows.size())
        return {};
    const Row &row = m_rows[index.row()];
    switch (role) {
    case SectionRole:
        return row.section;
    case FirstRole:
        return row.first;
    case CountRole:
        return row.count;
    case RevisionRole:
        return m_revision;
    default:
        return {};
    }
}

QHash<int, QByteArray> VideoRows::roleNames() const
{
    return {
        {SectionRole, "section"},
        {FirstRole, "first"},
        {CountRole, "count"},
        {RevisionRole, "revision"},
    };
}

QString VideoQuery::detailOf(const VideoInfo &v) const
{
    const QLocale locale = QLocale::system();
    if (m_sort == QLatin1String("year"))
        return v.year > 0 ? QString::number(v.year) : QString();
    if (m_sort == QLatin1String("added"))
        return tr("Added %1").arg(locale.toString(v.added.date(), QStringLiteral("d MMM yyyy")));
    if (m_sort == QLatin1String("size"))
        return locale.formattedDataSize(v.size, 1, QLocale::DataSizeTraditionalFormat);
    if (m_sort == QLatin1String("watched") && v.watchedAt > 0) {
        const QDate day = QDateTime::fromMSecsSinceEpoch(v.watchedAt).date();
        const qint64 daysAgo = day.daysTo(QDate::currentDate());
        return daysAgo <= 0 ? tr("Watched today")
             : daysAgo == 1 ? tr("Watched yesterday")
             : daysAgo < 7 ? tr("Watched %1 days ago").arg(daysAgo)
             : tr("Watched %1").arg(locale.toString(day, QStringLiteral("d MMM yyyy")));
    }
    return {};
}

// ---------------------------------------------------------------------------
// FolderModel
// ---------------------------------------------------------------------------

FolderModel::FolderModel(VideoLibrary *library, const QString &parentFolder, Mode mode, QObject *parent)
    : QAbstractListModel(parent)
    , m_library(library)
    , m_parentFolder(parentFolder)
    , m_mode(mode)
{
    // Covers fill in as thumbnails are made.
    connect(library, &VideoLibrary::videoChanged, this, [this](int libraryIndex) {
        for (int row = 0; row < m_entries.size(); ++row)
            if (m_entries[row].cover == libraryIndex)
                emit dataChanged(index(row), index(row), {ThumbnailRole, ThumbnailPendingRole});
    });
    connect(library, &VideoLibrary::thumbnailsQueued, this, [this] {
        if (!m_entries.isEmpty())
            emit dataChanged(index(0), index(m_entries.size() - 1), {ThumbnailPendingRole});
    });
    // A video's length is learned when its thumbnail is made, so the running times add up
    // as that goes on: once a second at most, rather than for every video.
    m_retotalTimer.setSingleShot(true);
    m_retotalTimer.setInterval(1000);
    connect(&m_retotalTimer, &QTimer::timeout, this, &FolderModel::retotal);
    connect(library, &VideoLibrary::videoChanged, this, [this] {
        if (!m_retotalTimer.isActive())
            m_retotalTimer.start();
    });
    refresh();
}

void FolderModel::retotal()
{
    if (!m_library || m_entries.isEmpty())
        return;
    QHash<QString, int> rowOf;
    for (int row = 0; row < m_entries.size(); ++row)
        rowOf.insert(m_entries[row].folder, row);
    QList<double> totals(m_entries.size(), 0.0);
    QList<qint64> watched(m_entries.size(), 0);
    const auto count = [&](int row, const VideoInfo &v) {
        totals[row] += qMax(0.0, v.duration);
        watched[row] = qMax(watched[row], v.watchedAt);
    };
    for (int i = 0; i < m_library->count(); ++i) {
        const VideoInfo &v = m_library->video(i);
        if (v.duration <= 0 && v.watchedAt <= 0)
            continue;
        if (m_mode == VideoFolders) {
            // Each folder counts only its own videos there.
            const int row = rowOf.value(v.dir, -1);
            if (row >= 0 && !v.external)
                count(row, v);
            continue;
        }
        // A sub-folder (or drive) counts the videos in the folders inside it too.
        for (QString dir = v.dir;;) {
            const int row = rowOf.value(dir, -1);
            if (row >= 0) {
                count(row, v);
                break;
            }
            const int slash = dir.lastIndexOf(QLatin1Char('/'));
            if (slash <= 0 || dir.size() <= v.root.size())
                break;
            dir.truncate(slash);
        }
    }
    bool changed = false;
    for (int row = 0; row < m_entries.size(); ++row) {
        Entry &entry = m_entries[row];
        if (qAbs(entry.duration - totals[row]) > 0.5 || entry.watchedAt != watched[row]) {
            entry.duration = totals[row];
            entry.watchedAt = watched[row];
            changed = true;
            emit dataChanged(index(row), index(row), {DurationTextRole, ScrollLabelRole});
        }
    }
    // Sorted by what changed: moved into place, but only if the order is really different.
    if (!changed || (m_sort != QLatin1String("duration") && m_sort != QLatin1String("watched")))
        return;
    QList<Entry> sorted = m_entries;
    sortEntries(sorted);
    const bool moved = !std::equal(sorted.cbegin(), sorted.cend(), m_entries.cbegin(),
                                   [](const Entry &a, const Entry &b) { return a.folder == b.folder; });
    if (!moved)
        return;
    // A change of layout rather than a reset, so the list stays where you've scrolled to.
    emit layoutAboutToBeChanged({}, QAbstractItemModel::VerticalSortHint);
    QHash<QString, int> newRow;
    for (int row = 0; row < sorted.size(); ++row)
        newRow.insert(sorted[row].folder, row);
    const QModelIndexList before = persistentIndexList();
    QModelIndexList after;
    for (const QModelIndex &old : before)
        after.append(index(newRow.value(m_entries[old.row()].folder)));
    m_entries = std::move(sorted);
    changePersistentIndexList(before, after);
    emit layoutChanged({}, QAbstractItemModel::VerticalSortHint);
}

int FolderModel::indexOf(const QString &folder) const
{
    for (int row = 0; row < m_entries.size(); ++row)
        if (m_entries[row].folder == folder)
            return row;
    return -1;
}

void FolderModel::setSort(const QString &sort)
{
    if (m_sort == sort)
        return;
    m_sort = sort;
    emit sortChanged();
    beginResetModel();
    sortEntries(m_entries);
    endResetModel();
}

void FolderModel::sortEntries(QList<Entry> &entries) const
{
    QCollator collator;
    collator.setNumericMode(true);
    collator.setCaseSensitivity(Qt::CaseInsensitive);
    // Biggest (or newest) first, then by name.
    const auto key = [this](const Entry &e) -> double {
        if (m_sort == QLatin1String("added"))
            return double(e.newest);
        if (m_sort == QLatin1String("watched"))
            return double(e.watchedAt);
        if (m_sort == QLatin1String("count"))
            return e.count;
        if (m_sort == QLatin1String("duration"))
            return e.duration;
        if (m_sort == QLatin1String("size"))
            return double(e.size);
        return 0;
    };
    std::sort(entries.begin(), entries.end(), [&](const Entry &a, const Entry &b) {
        const double ka = key(a), kb = key(b);
        if (ka != kb)
            return ka > kb;
        return collator.compare(a.name, b.name) < 0;
    });
}

void FolderModel::refresh()
{
    if (!m_library)
        return;

    // Extras and samples make poor covers; judged by the path inside the folder.
    const auto isExtra = [](const VideoInfo &v, const QString &folder) {
        const QString inside = v.path.mid(folder.size());
        return inside.contains(QLatin1String("extra"), Qt::CaseInsensitive)
            || inside.contains(QLatin1String("sample"), Qt::CaseInsensitive);
    };
    QMap<QString, Entry> byFolder;
    const auto add = [&](const QString &folder, const QString &name, int index) {
        Entry &entry = byFolder[folder];
        entry.name = name;
        entry.folder = folder;
        ++entry.count;
        const VideoInfo &v = m_library->video(index);
        entry.duration += qMax(0.0, v.duration);
        entry.size += v.size;
        entry.watchedAt = qMax(entry.watchedAt, v.watchedAt);
        if (v.added.isValid())
            entry.newest = qMax(entry.newest, v.added.toMSecsSinceEpoch());
        // The first video in natural order, but not an extra or a sample if possible.
        if (entry.cover < 0 || (isExtra(m_library->video(entry.cover), folder) && !isExtra(m_library->video(index), folder)))
            entry.cover = index;
    };

    if (m_mode == VideoFolders) {
        // Every folder with videos of its own, wherever it is in the library.
        for (int i = 0; i < m_library->count(); ++i) {
            const VideoInfo &v = m_library->video(i);
            if (!v.external)
                add(v.dir, v.dir == v.root ? m_library->folderName(v.root) : v.dir.section(QLatin1Char('/'), -1), i);
        }
    } else if (m_parentFolder.isEmpty()) {
        // The library as a whole: one entry per drive.
        for (int i = 0; i < m_library->count(); ++i) {
            const VideoInfo &v = m_library->video(i);
            if (!v.external)
                add(v.root, m_library->folderName(v.root), i);
        }
    } else {
        const QString prefix = m_parentFolder.endsWith(QLatin1Char('/')) ? m_parentFolder : m_parentFolder + QLatin1Char('/');
        for (int i = 0; i < m_library->count(); ++i) {
            const VideoInfo &v = m_library->video(i);
            const QString name = v.dir.mid(prefix.size()).section(QLatin1Char('/'), 0, 0);
            if (!v.dir.startsWith(prefix) || name.isEmpty())
                continue;   // outside this folder, or directly in it
            add(prefix + name, name, i);
        }
    }

    QList<Entry> entries = byFolder.values();
    if (m_mode == VideoFolders) {
        // Folders of the same name ("Season 1", "Camera") say which folder they're in.
        QHash<QString, int> named;
        for (const Entry &entry : std::as_const(entries))
            ++named[entry.name.toLower()];
        for (Entry &entry : entries) {
            const QString parent = entry.folder.section(QLatin1Char('/'), -2, -2);
            if (named.value(entry.name.toLower()) > 1 && !parent.isEmpty() && !parent.endsWith(QLatin1Char(':')))
                entry.name += QStringLiteral(" · ") + parent;
        }
    }
    sortEntries(entries);

    const bool countChanges = entries.size() != m_entries.size();
    beginResetModel();
    m_entries = std::move(entries);
    endResetModel();
    if (countChanges)
        emit countChanged();
}

int FolderModel::rowCount(const QModelIndex &parent) const
{
    return parent.isValid() ? 0 : m_entries.size();
}

QVariant FolderModel::data(const QModelIndex &index, int role) const
{
    if (!m_library || !index.isValid() || index.row() >= m_entries.size())
        return {};
    const Entry &entry = m_entries[index.row()];

    switch (role) {
    case NameRole:
        return entry.name;
    case FolderRole:
        return entry.folder;
    case CountRole:
        return entry.count;
    case CountTextRole:
        return entry.count == 1 ? tr("1 video") : tr("%1 videos").arg(entry.count);
    case ThumbnailRole:
        return entry.cover >= 0 ? m_library->thumbnailUrl(entry.cover) : QUrl();
    case ThumbnailPendingRole: {
        if (entry.cover < 0)
            return false;
        const VideoInfo &cover = m_library->video(entry.cover);
        return !cover.hasThumbnail && m_library->thumbnailPending(cover.path);
    }
    case LocationRole:
        return entry.folder.startsWith(QLatin1String("mtp://")) ? entry.folder : QDir::toNativeSeparators(entry.folder);
    case DurationTextRole:
        return formatTotalTime(entry.duration);
    case ScrollLabelRole: {
        const QLocale locale = QLocale::system();
        const auto month = [&](qint64 ms) {
            return locale.toString(QDateTime::fromMSecsSinceEpoch(ms).date(), QStringLiteral("MMMM yyyy"));
        };
        if (m_sort == QLatin1String("added"))
            return entry.newest > 0 ? month(entry.newest) : QString();
        if (m_sort == QLatin1String("watched"))
            return entry.watchedAt > 0 ? month(entry.watchedAt) : tr("Not watched");
        if (m_sort == QLatin1String("count"))
            return entry.count == 1 ? tr("1 video") : tr("%1 videos").arg(entry.count);
        if (m_sort == QLatin1String("duration"))
            return formatTotalTime(entry.duration);
        if (m_sort == QLatin1String("size"))
            return locale.formattedDataSize(entry.size, 1, QLocale::DataSizeTraditionalFormat);
        return firstLetter(entry.name);
    }
    default:
        return {};
    }
}

QHash<int, QByteArray> FolderModel::roleNames() const
{
    return {
        {NameRole, "name"},
        {FolderRole, "folder"},
        {CountRole, "count"},
        {CountTextRole, "countText"},
        {ThumbnailRole, "thumbnail"},
        {ThumbnailPendingRole, "thumbnailPending"},
        {LocationRole, "location"},
        {DurationTextRole, "durationText"},
        {ScrollLabelRole, "scrollLabel"},
    };
}

// ---------------------------------------------------------------------------
// PlaylistModel
// ---------------------------------------------------------------------------

PlaylistModel::PlaylistModel(VideoLibrary *library, QObject *parent)
    : QAbstractListModel(parent)
    , m_library(library)
{
    // Covers fill in as thumbnails are made.
    connect(library, &VideoLibrary::videoChanged, this, [this](int libraryIndex) {
        for (int row = 0; row < m_entries.size(); ++row)
            if (m_entries[row].cover == libraryIndex)
                emit dataChanged(index(row), index(row), {ThumbnailRole, ThumbnailPendingRole});
    });
    connect(library, &VideoLibrary::thumbnailsQueued, this, [this] {
        if (!m_entries.isEmpty())
            emit dataChanged(index(0), index(m_entries.size() - 1), {ThumbnailPendingRole});
    });
    refresh();
}

void PlaylistModel::refresh()
{
    if (!m_library)
        return;
    QList<Entry> entries;
    for (const Playlist &playlist : m_library->playlistList()) {
        const QList<int> videos = m_library->playlistIndexes(playlist);
        entries.append({playlist.id, playlist.name, int(videos.size()), videos.value(0, -1)});
    }
    const bool countChanges = entries.size() != m_entries.size();
    beginResetModel();
    m_entries = std::move(entries);
    endResetModel();
    if (countChanges)
        emit countChanged();
}

int PlaylistModel::rowCount(const QModelIndex &parent) const
{
    return parent.isValid() ? 0 : m_entries.size();
}

QVariant PlaylistModel::data(const QModelIndex &index, int role) const
{
    if (!m_library || !index.isValid() || index.row() >= m_entries.size())
        return {};
    const Entry &entry = m_entries[index.row()];

    switch (role) {
    case IdRole:
        return entry.id;
    case NameRole:
        return entry.name;
    case CountRole:
        return entry.count;
    case CountTextRole:
        return entry.count == 0 ? tr("No videos") : entry.count == 1 ? tr("1 video") : tr("%1 videos").arg(entry.count);
    case ThumbnailRole:
        return entry.cover >= 0 ? m_library->thumbnailUrl(entry.cover) : QUrl();
    case ThumbnailPendingRole: {
        if (entry.cover < 0)
            return false;
        const VideoInfo &cover = m_library->video(entry.cover);
        return !cover.hasThumbnail && m_library->thumbnailPending(cover.path);
    }
    default:
        return {};
    }
}

QHash<int, QByteArray> PlaylistModel::roleNames() const
{
    return {
        {IdRole, "playlistId"},
        {NameRole, "name"},
        {CountRole, "count"},
        {CountTextRole, "countText"},
        {ThumbnailRole, "thumbnail"},
        {ThumbnailPendingRole, "thumbnailPending"},
    };
}
