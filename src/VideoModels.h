#pragma once

#include <QAbstractListModel>
#include <QDateTime>
#include <QPointer>
#include <QQmlParserStatus>
#include <QStringList>
#include <QTimer>
#include <QtQml/qqmlregistration.h>

#include <functional>

class VideoLibrary;
struct VideoInfo;

// A list of library videos (a shelf, or one folder's videos).
class VideoModel : public QAbstractListModel
{
    Q_OBJECT
    QML_ELEMENT
    QML_UNCREATABLE("Get these from VideoLibrary")

    Q_PROPERTY(int count READ rowCount NOTIFY countChanged)

public:
    enum Role {
        PathRole = Qt::UserRole + 1,
        TitleRole,
        SubtitleRole,
        ThumbnailRole,
        DurationRole,
        DurationTextRole,
        ProgressRole,
        RemainingTextRole,
        FinishedRole,
        DetailRole,   // what the list is sorted by, where it isn't shown already ("1994", "1.2 GB")
        ThumbnailPendingRole,   // the thumbnail is still to be made
        DateTextRole,       // when the file was made (or last changed): "12 Mar 2026"
        FilePathRole,       // the whole path, as Windows writes it: "C:\Users\…\Trip.mp4"
        TimeLeftRole,       // "32 min left" (all of it for one not started), or "Watched"
        SectionRole,        // the heading it's under, where the list is grouped (see VideoQuery::group)
        ScrollLabelRole,    // what the scroller says beside it: the month, where it's sorted by date
    };

    using Source = std::function<QList<int>()>;

    VideoModel(VideoLibrary *library, Source source, QObject *parent = nullptr);

    int rowCount(const QModelIndex &parent = {}) const override;
    QVariant data(const QModelIndex &index, int role) const override;
    QHash<int, QByteArray> roleNames() const override;

    Q_INVOKABLE QString pathAt(int row) const;
    // Every video in the list, in order (for Play all).
    Q_INVOKABLE QStringList paths() const;
    Q_INVOKABLE int indexOf(const QString &path) const;
    // One row's roles by name ({path, title, thumbnail, …}), for a card that isn't a
    // delegate of the model itself (see VideoRows).
    Q_INVOKABLE QVariantMap get(int row) const;

    // Re-reads the list from the library.
    void refresh();

signals:
    void countChanged();

protected:
    // For a subclass that connects to the library later, with attach().
    explicit VideoModel(QObject *parent = nullptr);
    void attach(VideoLibrary *library, Source source);
    VideoLibrary *library() const { return m_library; }
    virtual QString detailOf(const VideoInfo &) const { return {}; }
    virtual QString sectionOf(const VideoInfo &) const { return {}; }
    // A list in name order (a folder's own videos) says the first letter.
    virtual QString scrollLabelOf(const VideoInfo &video) const;

private:
    void onVideoChanged(int libraryIndex);

    QPointer<VideoLibrary> m_library;
    Source m_source;
    QList<int> m_rows;          // indexes into the library
    QHash<int, int> m_rowOf;    // and back, so one video's change is found at once
    bool m_stale = false;       // the library was rebuilt since the last refresh
};

// The watch history: like VideoModel, with the day each was watched as its detail
// ("Today", "Yesterday", "Monday", "12 Oct 2026"), for grouping by day.
class HistoryModel : public VideoModel
{
    Q_OBJECT
    QML_ELEMENT
    QML_UNCREATABLE("Get it from VideoLibrary")

public:
    HistoryModel(VideoLibrary *library, Source source, QObject *parent = nullptr);

protected:
    QString detailOf(const VideoInfo &video) const override;
};

// The videos in a folder and its sub-folders (or the library, or every drive),
// narrowed down by search text and filters, in the chosen order. Behind the
// Library's sort and filter bar, and Search:
//
//     VideoQuery { folder: page.folder; sort: "year"; length: "long" }
class VideoQuery : public VideoModel, public QQmlParserStatus
{
    Q_OBJECT
    QML_ELEMENT
    Q_INTERFACES(QQmlParserStatus)

    // An absolute folder, or "" for the library as a whole.
    Q_PROPERTY(QString folder READ folder WRITE setFolder NOTIFY queryChanged)
    // With folder "": "library" (the default), "drives" (every connected drive) or "phones".
    Q_PROPERTY(QString source READ source WRITE setSource NOTIFY queryChanged)
    // Matched against titles, then folder names; "" matches everything.
    Q_PROPERTY(QString text READ text WRITE setText NOTIFY queryChanged)
    // "relevance" (best search match first), "name", "added", "watched", "year", "duration" or "size".
    Q_PROPERTY(QString sort READ sort WRITE setSort NOTIFY queryChanged)
    // Filters; "" for any. length: "short" (under 5 min), "medium" (5-30), "long" (30-90),
    // "feature" (90+). progress: "unwatched", "started", "watched". type: a file
    // extension ("mp4"). resolution: "4k", "1440", "1080", "720", "sd".
    Q_PROPERTY(QString length READ length WRITE setLength NOTIFY queryChanged)
    Q_PROPERTY(QString progress READ progress WRITE setProgress NOTIFY queryChanged)
    Q_PROPERTY(QString type READ type WRITE setType NOTIFY queryChanged)
    Q_PROPERTY(QString resolution READ resolution WRITE setResolution NOTIFY queryChanged)
    // The file types in the folder (whatever the filters), for the type filter: "avi", "mp4".
    Q_PROPERTY(QStringList types READ types NOTIFY typesChanged)
    // Off while its list isn't on show (a folder page in its Folders view): it then lists
    // nothing, and doesn't look through the library each time the library changes.
    Q_PROPERTY(bool active READ active WRITE setActive NOTIFY queryChanged)
    // Some filter is on (length, progress, type or resolution), so videos may be left out.
    Q_PROPERTY(bool filtered READ filtered NOTIFY queryChanged)
    // Headings to put the videos under: "" for none, "date" (the month each was made in,
    // newest first) or "folder" (the folder each is in, by name). Each group keeps the sort.
    Q_PROPERTY(QString group READ group WRITE setGroup NOTIFY queryChanged)

public:
    explicit VideoQuery(QObject *parent = nullptr);

    QString folder() const { return m_folder; }
    QString source() const { return m_source; }
    QString text() const { return m_text; }
    QString sort() const { return m_sort; }
    QString length() const { return m_length; }
    QString progress() const { return m_progress; }
    QString type() const { return m_type; }
    QString resolution() const { return m_resolution; }
    QStringList types() const { return m_types; }
    QString group() const { return m_group; }
    bool active() const { return m_active; }
    bool filtered() const
    {
        return !m_length.isEmpty() || !m_progress.isEmpty() || !m_type.isEmpty() || !m_resolution.isEmpty();
    }

    void setFolder(const QString &folder) { set(m_folder, folder); }
    void setSource(const QString &source) { set(m_source, source); }
    void setText(const QString &text) { set(m_text, text); }
    void setSort(const QString &sort);
    void setLength(const QString &length) { set(m_length, length); }
    void setProgress(const QString &progress) { set(m_progress, progress); }
    void setType(const QString &type) { set(m_type, type); }
    void setResolution(const QString &resolution) { set(m_resolution, resolution); }
    void setActive(bool active);
    void setGroup(const QString &group);

    void classBegin() override {}
    void componentComplete() override;

signals:
    void queryChanged();
    void typesChanged();

protected:
    QString detailOf(const VideoInfo &video) const override;
    QString sectionOf(const VideoInfo &video) const override;
    QString scrollLabelOf(const VideoInfo &video) const override;

private:
    void set(QString &member, const QString &value);
    void update();
    QList<int> find();

    bool m_complete = false;
    bool m_active = true;
    QString m_folder;
    QString m_source = QStringLiteral("library");
    QString m_text;
    QString m_sort = QStringLiteral("name");
    QString m_length;
    QString m_progress;
    QString m_type;
    QString m_resolution;
    QString m_group;
    QStringList m_types;
};

// A VideoQuery's videos in rows of `columns` cards, for a grid with headings: each group
// (see VideoQuery::group) starts on a row of its own, and a row's section is its group's
// heading. A GridView can't put headings between its cards, but a ListView of these rows
// can, and still only makes the rows on screen, so thousands of videos stay quick. Each
// card reads its video with query.get(first + i); revision goes up when a video in the
// row changes (its thumbnail is made), so the cards read it again.
//
//     ListView { model: VideoRows { query: results; columns: 4 }; section.property: "section" }
class VideoRows : public QAbstractListModel
{
    Q_OBJECT
    QML_ELEMENT

    Q_PROPERTY(VideoQuery *query READ query WRITE setQuery NOTIFY queryChanged)
    Q_PROPERTY(int columns READ columns WRITE setColumns NOTIFY columnsChanged)

public:
    enum Role {
        SectionRole = Qt::UserRole + 1,
        FirstRole,      // the query row of the row's first video
        CountRole,      // how many videos are in the row (fewer than columns at a group's end)
        RevisionRole,
    };

    explicit VideoRows(QObject *parent = nullptr);

    VideoQuery *query() const { return m_query; }
    void setQuery(VideoQuery *query);
    int columns() const { return m_columns; }
    void setColumns(int columns);
    // The row a video is in (by its row in the query); -1 if it isn't listed.
    Q_INVOKABLE int rowOf(int video) const;

    int rowCount(const QModelIndex &parent = {}) const override;
    QVariant data(const QModelIndex &index, int role) const override;
    QHash<int, QByteArray> roleNames() const override;

signals:
    void queryChanged();
    void columnsChanged();

private:
    struct Row
    {
        QString section;
        int first = 0;
        int count = 0;
    };

    void rebuild();
    void onDataChanged(const QModelIndex &top, const QModelIndex &bottom);

    QPointer<VideoQuery> m_query;
    int m_columns = 1;
    QList<Row> m_rows;
    QStringList m_sections;   // each video's, to tell when a change moves one to another group
    QList<int> m_rowOf;       // the row each video is in
    int m_revision = 0;
};

// Folders, each with a cover thumbnail: the sub-folders of a folder (for "",
// the library's drives), or every folder in the library with videos of its own.
class FolderModel : public QAbstractListModel
{
    Q_OBJECT
    QML_ELEMENT
    QML_UNCREATABLE("Get these from VideoLibrary")

    Q_PROPERTY(int count READ rowCount NOTIFY countChanged)
    // The order: "name" (the default), "added" (newest video first), "watched" (most recently
    // watched first), "count" (most videos), "duration" (longest running time) or "size".
    Q_PROPERTY(QString sort READ sort WRITE setSort NOTIFY sortChanged)

public:
    enum Role {
        NameRole = Qt::UserRole + 1,
        FolderRole,
        CountRole,
        CountTextRole,
        ThumbnailRole,
        ThumbnailPendingRole,   // the cover is still to be made
        LocationRole,           // the folder, as Windows writes it: "C:\Users\me\Videos\Trips"
        DurationTextRole,       // all its videos' running time: "3 h 20 min" ("" while none is known)
        ScrollLabelRole,        // what the scroller says beside it: what the folders are in order of there
    };

    enum Mode { Children, VideoFolders };

    FolderModel(VideoLibrary *library, const QString &parentFolder, Mode mode, QObject *parent = nullptr);

    int rowCount(const QModelIndex &parent = {}) const override;
    QVariant data(const QModelIndex &index, int role) const override;
    QHash<int, QByteArray> roleNames() const override;

    void refresh();
    // Adds up each folder's running time and last watch again (lengths come in as videos are
    // looked at; watching moves a folder up "Recently watched"), and re-sorts if that changes
    // the order.
    void retotal();

    QString sort() const { return m_sort; }
    void setSort(const QString &sort);
    // The row a folder is in; -1 if it isn't listed.
    Q_INVOKABLE int indexOf(const QString &folder) const;

signals:
    void countChanged();
    void sortChanged();

private:
    struct Entry
    {
        QString name;
        QString folder;
        int count = 0;
        double duration = 0;   // of the videos whose length is known yet
        qint64 newest = 0;     // when its newest video was added (ms)
        qint64 watchedAt = 0;  // when one of its videos was last watched (ms); 0 if none
        qint64 size = 0;       // all its videos, in bytes
        int cover = -1;   // library index of the video used as the cover
    };

    // Puts the folders in the chosen order; ties (and "name") by name, numbers in order.
    void sortEntries(QList<Entry> &entries) const;

    QPointer<VideoLibrary> m_library;
    QString m_parentFolder;
    Mode m_mode = Children;
    QList<Entry> m_entries;
    QString m_sort = QStringLiteral("name");
    QTimer m_retotalTimer;   // one recount for many changes (thumbnails come in by the hundred)
};

// The user's playlists (see VideoLibrary::playlists), most recently added to first, each
// with its first video's thumbnail as the cover and how many of its videos are here now.
class PlaylistModel : public QAbstractListModel
{
    Q_OBJECT
    QML_ELEMENT
    QML_UNCREATABLE("Get it from VideoLibrary")

    Q_PROPERTY(int count READ rowCount NOTIFY countChanged)

public:
    enum Role {
        IdRole = Qt::UserRole + 1,
        NameRole,
        CountRole,
        CountTextRole,
        ThumbnailRole,
        ThumbnailPendingRole,   // the cover is still to be made
    };

    explicit PlaylistModel(VideoLibrary *library, QObject *parent = nullptr);

    int rowCount(const QModelIndex &parent = {}) const override;
    QVariant data(const QModelIndex &index, int role) const override;
    QHash<int, QByteArray> roleNames() const override;

    void refresh();

signals:
    void countChanged();

private:
    struct Entry
    {
        QString id;
        QString name;
        int count = 0;
        int cover = -1;   // library index of the video used as the cover
    };

    QPointer<VideoLibrary> m_library;
    QList<Entry> m_entries;
};

QString formatDuration(double seconds);
// A running time in words, to the minute: "3 h 20 min", "45 min" ("" for none).
QString formatTotalTime(double seconds);
// "2 Jan 2022, 2:16 PM" in local time (the clock as the system shows it: 12 or 24 hours).
QString formatDateTime(const QDateTime &time);
// Text as search compares it, as Blimp does: lowercase, without accents ("é" is
// "e"), apostrophes dropped ("Don't" is "dont"), other punctuation as single
// spaces, and "&" as "and".
QString searchKey(const QString &text);
// "Season 2 · House MD…" for a folder relative to the library root.
QString folderLabel(const QString &folder, const QString &rootName);
